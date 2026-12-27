package xyz.zhangxiuyan.manage.reader.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;

/**
 * 章节/元数据 Redis 缓存：按 user + mapping + sourceVersion 隔离；只缓存成功结果；
 * 单值超过上限不缓存；支持强制刷新；书源编辑导致 sourceVersion 变化后旧键自然失效。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SourceCacheService {

    private final StringRedisTemplate redis;
    private final ReaderOnlineProperties properties;
    private final ObjectMapper objectMapper;

    public record ChapterCacheEntry(String title, String html) {
    }

    public String chapterKey(Long userId, Long mappingId, String sourceVersion, String chapterUrl) {
        String urlHash = DigestUtils.md5Hex(chapterUrl == null ? "" : chapterUrl);
        return "reader:chapter:" + userId + ":" + mappingId + ":" + safeVersion(sourceVersion) + ":" + urlHash;
    }

    public String metaKey(Long userId, Long sourceId, String sourceVersion, String operation, String url) {
        String urlHash = DigestUtils.md5Hex(url == null ? "" : url);
        return "reader:meta:" + userId + ":" + sourceId + ":" + safeVersion(sourceVersion) + ":"
                + operation + ":" + urlHash;
    }

    public ChapterCacheEntry getChapter(Long userId, Long mappingId, String sourceVersion, String chapterUrl) {
        String key = chapterKey(userId, mappingId, sourceVersion, chapterUrl);
        try {
            String json = redis.opsForValue().get(key);
            if (json == null || json.isBlank()) {
                return null;
            }
            return objectMapper.readValue(json, ChapterCacheEntry.class);
        } catch (Exception e) {
            log.debug("Chapter cache read failed: {}", e.getMessage());
            return null;
        }
    }

    public void putChapter(Long userId, Long mappingId, String sourceVersion, String chapterUrl,
                           ChapterCacheEntry entry) {
        if (entry == null) {
            return;
        }
        String key = chapterKey(userId, mappingId, sourceVersion, chapterUrl);
        try {
            String json = objectMapper.writeValueAsString(entry);
            if (json.getBytes(StandardCharsets.UTF_8).length > properties.getChapterCacheMaxBytes()) {
                return;
            }
            redis.opsForValue().set(key, json, Duration.ofHours(Math.max(1, properties.getChapterCacheTtlHours())));
        } catch (Exception e) {
            log.debug("Chapter cache write failed: {}", e.getMessage());
        }
    }

    public String getMeta(String key) {
        try {
            String json = redis.opsForValue().get(key);
            return json == null || json.isBlank() ? null : json;
        } catch (Exception e) {
            log.debug("Meta cache read failed: {}", e.getMessage());
            return null;
        }
    }

    public void putMeta(String key, String json) {
        if (json == null) {
            return;
        }
        try {
            if (json.getBytes(StandardCharsets.UTF_8).length > properties.getChapterCacheMaxBytes()) {
                return;
            }
            redis.opsForValue().set(key, json, Duration.ofHours(Math.max(1, properties.getMetaCacheTtlHours())));
        } catch (Exception e) {
            log.debug("Meta cache write failed: {}", e.getMessage());
        }
    }

    /**
     * 清理指定用户某映射下的全部章节缓存。
     */
    public void clearMappingCache(Long userId, Long mappingId) {
        try {
            String pattern = "reader:chapter:" + userId + ":" + mappingId + ":*";
            Set<String> keys = redis.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redis.delete(keys);
            }
        } catch (Exception e) {
            log.debug("Clear mapping cache failed: {}", e.getMessage());
        }
    }

    private String safeVersion(String sourceVersion) {
        return sourceVersion == null || sourceVersion.isBlank() ? "0" : sourceVersion;
    }
}
