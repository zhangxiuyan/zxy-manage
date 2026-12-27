package xyz.zhangxiuyan.manage.reader.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.entity.vo.SearchResponseVO;
import xyz.zhangxiuyan.manage.reader.mapper.BookSourceMapper;
import xyz.zhangxiuyan.manage.reader.source.SourceData;
import xyz.zhangxiuyan.manage.reader.source.SourceEngine;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OnlineSearchServiceTest {

    @Mock
    private BookSourceMapper sourceMapper;
    @Mock
    private SourceEngine sourceEngine;

    private OnlineSearchService service;

    @AfterEach
    void tearDown() {
        if (service != null) {
            service.shutdown();
        }
    }

    private BookSource source(long id, String name, int priority) {
        BookSource source = new BookSource();
        source.setId(id);
        source.setOwnerId(9L);
        source.setName(name);
        source.setBookSourceUrl("https://s" + id + ".example.com");
        source.setPriority(priority);
        source.setEnabled(1);
        source.setDeleted(0);
        return source;
    }

    private List<SourceData.SearchItem> items(String prefix, int count) {
        List<SourceData.SearchItem> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(new SourceData.SearchItem(prefix + i, "作者", null, null, null, null, null,
                    "https://example.com/" + prefix + i));
        }
        return list;
    }

    @Test
    @DisplayName("每源最多 20 条、按书源优先级排序，截断时 truncated=true")
    void capsPerSourceAndOrdersByPriority() {
        ReaderOnlineProperties props = new ReaderOnlineProperties();
        service = new OnlineSearchService(sourceMapper, sourceEngine, props);
        BookSource s1 = source(1L, "源一", 10);
        BookSource s2 = source(2L, "源二", 5);
        when(sourceMapper.selectList(any())).thenReturn(List.of(s1, s2));
        when(sourceEngine.search(eq(9L), eq(s1), eq("斗罗"), eq(1), eq(false))).thenReturn(items("A", 25));
        when(sourceEngine.search(eq(9L), eq(s2), eq("斗罗"), eq(1), eq(false))).thenReturn(items("B", 3));

        SearchResponseVO response = service.search(9L, "斗罗");

        assertThat(response.groups()).hasSize(2);
        assertThat(response.groups().get(0).sourceId()).isEqualTo("1");
        assertThat(response.groups().get(0).status()).isEqualTo("success");
        assertThat(response.groups().get(0).items()).hasSize(20);
        assertThat(response.groups().get(0).items().get(0).bookName()).isEqualTo("A0");
        assertThat(response.groups().get(0).truncated()).isTrue();
        assertThat(response.groups().get(1).items()).hasSize(3);
        assertThat(response.groups().get(1).truncated()).isFalse();
        assertThat(response.truncated()).isTrue();
    }

    @Test
    @DisplayName("全局最多 100 条：超过后后续书源被截断且不再返回条目")
    void capsGlobalTotal() {
        ReaderOnlineProperties props = new ReaderOnlineProperties();
        props.setSearchMaxPerSource(10);
        props.setSearchMaxTotal(5);
        service = new OnlineSearchService(sourceMapper, sourceEngine, props);
        BookSource s1 = source(1L, "源一", 10);
        BookSource s2 = source(2L, "源二", 5);
        when(sourceMapper.selectList(any())).thenReturn(List.of(s1, s2));
        when(sourceEngine.search(eq(9L), eq(s1), eq("k"), eq(1), eq(false))).thenReturn(items("A", 10));
        when(sourceEngine.search(eq(9L), eq(s2), eq("k"), eq(1), eq(false))).thenReturn(items("B", 3));

        SearchResponseVO response = service.search(9L, "k");

        assertThat(response.groups().get(0).items()).hasSize(5);
        assertThat(response.groups().get(0).truncated()).isTrue();
        assertThat(response.groups().get(1).items()).isEmpty();
        assertThat(response.groups().get(1).truncated()).isTrue();
        assertThat(response.truncated()).isTrue();
    }

    @Test
    @DisplayName("deadline 到达时返回已完成部分，未完成书源标记 timeout")
    void returnsPartialOnDeadline() throws Exception {
        ReaderOnlineProperties props = new ReaderOnlineProperties();
        props.setSearchDeadlineMs(250);
        service = new OnlineSearchService(sourceMapper, sourceEngine, props);
        BookSource s1 = source(1L, "快源", 10);
        BookSource s2 = source(2L, "慢源", 5);
        when(sourceMapper.selectList(any())).thenReturn(List.of(s1, s2));
        when(sourceEngine.search(eq(9L), eq(s1), eq("k"), eq(1), eq(false))).thenReturn(items("A", 2));
        when(sourceEngine.search(eq(9L), eq(s2), eq("k"), eq(1), eq(false))).thenAnswer(invocation -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return items("B", 2);
        });

        SearchResponseVO response = service.search(9L, "k");

        assertThat(response.groups()).hasSize(2);
        assertThat(response.groups().get(0).status()).isEqualTo("success");
        assertThat(response.groups().get(0).items()).hasSize(2);
        assertThat(response.groups().get(1).status()).isEqualTo("timeout");
        assertThat(response.groups().get(1).items()).isEmpty();
        assertThat(response.groups().get(1).error()).contains("deadline");
    }
}
