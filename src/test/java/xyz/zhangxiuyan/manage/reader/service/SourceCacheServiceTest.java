package xyz.zhangxiuyan.manage.reader.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;

import java.time.Duration;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SourceCacheServiceTest {

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOps;

    private ReaderOnlineProperties props;
    private SourceCacheService service;

    @BeforeEach
    void setUp() {
        props = new ReaderOnlineProperties();
        service = new SourceCacheService(redis, props, new ObjectMapper());
    }

    @Test
    @DisplayName("缓存键包含 userId + mappingId + sourceVersion + chapterUrl 哈希；书源版本变化后键随之失效")
    void cacheKeyIncludesIsolationAndSourceVersion() {
        String keyV1 = service.chapterKey(9L, 20L, "version-1", "https://example.com/chapter/1");
        String keyV2 = service.chapterKey(9L, 20L, "version-2", "https://example.com/chapter/1");
        String otherUser = service.chapterKey(10L, 20L, "version-1", "https://example.com/chapter/1");

        assertThat(keyV1).startsWith("reader:chapter:9:20:version-1:");
        assertThat(keyV1).isNotEqualTo(keyV2);
        assertThat(keyV1).isNotEqualTo(otherUser);
    }

    @Test
    @DisplayName("缓存章节写入使用 24h TTL；超过单值上限（2MB）时不写入")
    void putChapterRespectsTtlAndSizeLimit() {
        when(redis.opsForValue()).thenReturn(valueOps);
        props.setChapterCacheMaxBytes(64);

        service.putChapter(9L, 20L, "v1", "https://example.com/c/1",
                new SourceCacheService.ChapterCacheEntry("标题", "x".repeat(200)));

        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));

        service.putChapter(9L, 20L, "v1", "https://example.com/c/1",
                new SourceCacheService.ChapterCacheEntry("标题", "<p>正文</p>"));

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);
        verify(valueOps).set(keyCaptor.capture(), anyString(), ttlCaptor.capture());
        assertThat(keyCaptor.getValue()).startsWith("reader:chapter:9:20:v1:");
        assertThat(ttlCaptor.getValue()).isEqualTo(Duration.ofHours(24));
    }

    @Test
    @DisplayName("Redis 读取异常时视为缓存未命中（不缓存失败结果）")
    void getChapterReturnsNullOnRedisError() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenThrow(new RuntimeException("redis down"));

        assertThat(service.getChapter(9L, 20L, "v1", "https://example.com/c/1")).isNull();
    }

    @Test
    @DisplayName("删除在线书时按 userId+mappingId 清理章节缓存")
    void clearMappingCacheUsesUserScopedPattern() {
        when(redis.keys("reader:chapter:9:20:*")).thenReturn(Set.of("reader:chapter:9:20:v1:abc"));

        service.clearMappingCache(9L, 20L);

        verify(redis).delete(eq(Set.of("reader:chapter:9:20:v1:abc")));
    }
}
