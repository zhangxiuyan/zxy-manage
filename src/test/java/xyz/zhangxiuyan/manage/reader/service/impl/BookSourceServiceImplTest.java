package xyz.zhangxiuyan.manage.reader.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceImportDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceTestDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceUpdateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceImportResultVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceTestVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.mapper.BookSourceMapper;
import xyz.zhangxiuyan.manage.reader.mapper.SourceBookMappingMapper;
import xyz.zhangxiuyan.manage.reader.source.SourceData;
import xyz.zhangxiuyan.manage.reader.source.SourceEngine;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookSourceServiceImplTest {

    @Mock
    private BookSourceMapper sourceMapper;
    @Mock
    private SourceBookMappingMapper mappingMapper;
    @Mock
    private SourceEngine sourceEngine;

    private ReaderOnlineProperties props;
    private BookSourceServiceImpl service;

    @BeforeEach
    void setUp() {
        props = new ReaderOnlineProperties();
        service = new BookSourceServiceImpl(sourceMapper, mappingMapper, sourceEngine, new ObjectMapper(), props);
    }

    private BookSource existingSource(Long id) {
        BookSource source = new BookSource();
        source.setId(id);
        source.setOwnerId(9L);
        source.setName("旧源");
        source.setBookSourceUrl("https://old.example.com");
        source.setPriority(0);
        source.setEnabled(1);
        source.setDeleted(0);
        source.setRawJson("{\"bookSourceName\":\"旧源\",\"bookSourceUrl\":\"https://old.example.com\"}");
        source.setSourceVersion("old-version");
        return source;
    }

    @Test
    @DisplayName("导入单对象/数组：忽略传入 id 生成新记录，保留原始字段并给 js_unsupported warnings")
    void importCreatesSources() {
        when(sourceMapper.selectOne(any())).thenReturn(null);
        when(sourceMapper.selectCount(any())).thenReturn(0L);
        when(sourceMapper.insert(any(BookSource.class))).thenReturn(1);
        String json = "[{\"id\":999,\"bookSourceName\":\"源A\",\"bookSourceUrl\":\"https://a.example.com\","
                + "\"weight\":5,\"ruleSearch\":{\"bookList\":\"@js:result\"}},"
                + "{\"bookSourceName\":\"源B\",\"bookSourceUrl\":\"https://b.example.com\",\"enabled\":false}]";

        SourceImportResultVO result = service.importSources(9L, new SourceImportDTO(json, null));

        assertThat(result.created()).isEqualTo(2);
        assertThat(result.failed()).isZero();
        ArgumentCaptor<BookSource> captor = ArgumentCaptor.forClass(BookSource.class);
        verify(sourceMapper, times(2)).insert(captor.capture());
        BookSource first = captor.getAllValues().get(0);
        assertThat(first.getId()).isNull();
        assertThat(first.getName()).isEqualTo("源A");
        assertThat(first.getPriority()).isEqualTo(5);
        assertThat(first.getRawJson()).contains("\"id\":999");
        assertThat(first.getSourceVersion()).hasSize(64);
        assertThat(result.items().get(0).warnings()).contains("js_unsupported:ruleSearch.bookList");
        BookSource second = captor.getAllValues().get(1);
        assertThat(second.getEnabled()).isZero();
    }

    @Test
    @DisplayName("重复 bookSourceUrl：默认 skip，可选 overwrite 并刷新 sourceVersion")
    void importDuplicateSkipOrOverwrite() {
        BookSource existing = existingSource(5L);
        when(sourceMapper.selectOne(any())).thenReturn(existing);
        when(sourceMapper.updateById(any(BookSource.class))).thenReturn(1);
        String json = "{\"bookSourceName\":\"新源\",\"bookSourceUrl\":\"https://old.example.com\"}";

        SourceImportResultVO skipped = service.importSources(9L, new SourceImportDTO(json, "skip"));
        assertThat(skipped.skipped()).isEqualTo(1);
        assertThat(skipped.created()).isZero();
        verify(sourceMapper, never()).updateById(any(BookSource.class));
        assertThat(existing.getSourceVersion()).isEqualTo("old-version");

        SourceImportResultVO overwritten = service.importSources(9L, new SourceImportDTO(json, "overwrite"));
        assertThat(overwritten.overwritten()).isEqualTo(1);
        verify(sourceMapper).updateById(existing);
        assertThat(existing.getName()).isEqualTo("新源");
        assertThat(existing.getSourceVersion()).isNotEqualTo("old-version");
    }

    @Test
    @DisplayName("导入拒绝非法 JSON、超大小与超数量")
    void importRejectsInvalidAndOversized() {
        assertCode(() -> service.importSources(9L, new SourceImportDTO("{bad", null)),
                ReaderErrorCode.SOURCE_IMPORT_INVALID);

        props.setImportMaxBytes(10);
        assertCode(() -> service.importSources(9L, new SourceImportDTO("{\"bookSourceUrl\":\"https://a.com\"}", null)),
                ReaderErrorCode.SOURCE_IMPORT_TOO_LARGE);

        props.setImportMaxBytes(5 * 1024 * 1024);
        props.setImportMaxSources(1);
        String two = "[{\"bookSourceUrl\":\"https://a.com\"},{\"bookSourceUrl\":\"https://b.com\"}]";
        assertCode(() -> service.importSources(9L, new SourceImportDTO(two, null)),
                ReaderErrorCode.SOURCE_IMPORT_TOO_LARGE);
    }

    @Test
    @DisplayName("跨用户访问/导出/测试/删除他人书源被拒绝（不泄露存在性）")
    void crossUserAccessDenied() {
        when(sourceMapper.selectOne(any())).thenReturn(null);

        assertCode(() -> service.get(9L, 5L), ReaderErrorCode.SOURCE_NOT_FOUND);
        assertCode(() -> service.delete(9L, 5L), ReaderErrorCode.SOURCE_NOT_FOUND);
        assertCode(() -> service.exportSource(9L, 5L), ReaderErrorCode.SOURCE_NOT_FOUND);
        assertCode(() -> service.exportSources(9L, List.of(5L)), ReaderErrorCode.SOURCE_NOT_FOUND);
        assertCode(() -> service.test(9L, 5L, new SourceTestDTO("search", "kw", null, null)),
                ReaderErrorCode.SOURCE_NOT_FOUND);
    }

    @Test
    @DisplayName("删除语义：被映射引用时拒绝；无引用时软删")
    void deleteSemantics() {
        when(sourceMapper.selectOne(any())).thenReturn(existingSource(5L));
        when(mappingMapper.selectCount(any())).thenReturn(1L, 0L);
        when(sourceMapper.update(isNull(), any())).thenReturn(1);

        assertCode(() -> service.delete(9L, 5L), ReaderErrorCode.SOURCE_IN_USE);
        verify(sourceMapper, never()).update(isNull(), any());

        service.delete(9L, 5L);
        verify(sourceMapper).update(isNull(), any());
    }

    @Test
    @DisplayName("更新 rawJson 刷新 sourceVersion 并检测 bookSourceUrl 冲突")
    void updateRefreshesVersionAndChecksDuplicate() {
        BookSource existing = existingSource(5L);
        when(sourceMapper.selectOne(any())).thenReturn(existing, (BookSource) null);
        when(sourceMapper.updateById(any(BookSource.class))).thenReturn(1);
        String newRaw = "{\"bookSourceName\":\"改名\",\"bookSourceUrl\":\"https://new.example.com\"}";

        service.update(9L, 5L, new SourceUpdateDTO(newRaw, null, "组A", 9, 0));

        assertThat(existing.getSourceVersion()).isNotEqualTo("old-version");
        assertThat(existing.getName()).isEqualTo("改名");
        assertThat(existing.getBookSourceUrl()).isEqualTo("https://new.example.com");
        assertThat(existing.getGroupName()).isEqualTo("组A");
        assertThat(existing.getPriority()).isEqualTo(9);
        assertThat(existing.getEnabled()).isZero();
        verify(sourceMapper).updateById(existing);

        BookSource other = existingSource(6L);
        BookSource current = existingSource(5L);
        when(sourceMapper.selectOne(any())).thenReturn(current, other);
        assertCode(() -> service.update(9L, 5L, new SourceUpdateDTO(newRaw, null, null, null, null)),
                ReaderErrorCode.SOURCE_URL_EXISTS);
    }

    @Test
    @DisplayName("测试控制台返回脱敏诊断（Cookie 值被掩码）与结果摘要")
    void testConsoleMasksSecrets() {
        BookSource source = existingSource(5L);
        source.setRawJson("{\"bookSourceName\":\"测试源\",\"bookSourceUrl\":\"https://example.com\","
                + "\"header\":\"{\\\"Cookie\\\":\\\"secretcookie\\\",\\\"User-Agent\\\":\\\"UA\\\"}\"}");
        when(sourceMapper.selectOne(any())).thenReturn(source);
        when(sourceEngine.search(eq(9L), any(BookSource.class), eq("关键词"), eq(1), eq(true)))
                .thenReturn(List.of(new SourceData.SearchItem("书名", "作者", null, null, null, null, null,
                        "https://example.com/book/1")));

        SourceTestVO vo = service.test(9L, 5L, new SourceTestDTO("search", "关键词", null, null));

        assertThat(vo.success()).isTrue();
        assertThat(vo.operation()).isEqualTo("search");
        String diagnostics = String.join("|", vo.diagnostics());
        assertThat(diagnostics).doesNotContain("secretcookie");
        assertThat(diagnostics).contains("Cookie=***");
        assertThat(vo.result().toString()).contains("书名");
    }

    private void assertCode(Runnable action, ReaderErrorCode code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(code.getCode()));
    }
}
