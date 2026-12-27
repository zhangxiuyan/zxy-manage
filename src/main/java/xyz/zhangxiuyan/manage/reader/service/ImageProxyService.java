package xyz.zhangxiuyan.manage.reader.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.infra.file.FileMagicNumberDetector;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.source.OutboundRequestException;
import xyz.zhangxiuyan.manage.reader.source.SafeHttpClient;
import xyz.zhangxiuyan.manage.reader.source.SafeHttpRequest;
import xyz.zhangxiuyan.manage.reader.source.SafeHttpResponse;
import xyz.zhangxiuyan.manage.reader.source.SourceRateLimiter;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 章节外链图片代理：复用 SafeHttpClient（同一套 SSRF 策略），仅允许常见位图 image/*，
 * 大小上限 5MB，短超时，按书源补 Referer，按 userId+url 做短期内存缓存。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageProxyService {

    private final SafeHttpClient safeHttpClient;
    private final SourceRateLimiter rateLimiter;
    private final BookSourceService bookSourceService;
    private final ReaderOnlineProperties properties;

    private final Map<String, CacheEntry> cache = new LinkedHashMap<>(64, 0.75f, true);

    public record ImageData(byte[] bytes, String contentType) {
    }

    private record CacheEntry(byte[] bytes, String contentType, long expiresAt) {
    }

    public ImageData fetch(Long ownerId, String url, Long sourceId) {
        if (url == null || url.isBlank() || url.length() > 2048) {
            throw new BusinessException(ReaderErrorCode.IMAGE_PROXY_FAILED, "invalid image url");
        }
        String trimmedUrl = url.trim();
        String cacheKey = ownerId + ":" + DigestUtils.md5Hex(trimmedUrl);
        ImageData cached = getCached(cacheKey);
        if (cached != null) {
            return cached;
        }

        rateLimiter.consumeQuota(ownerId);
        Map<String, String> headers = new LinkedHashMap<>();
        if (sourceId != null) {
            BookSource source = bookSourceService.requireOwnedSource(ownerId, sourceId);
            if (source.getBookSourceUrl() != null && !source.getBookSourceUrl().isBlank()) {
                headers.put("Referer", source.getBookSourceUrl());
            }
        }
        int totalTimeout = Math.min(properties.getRequestTimeoutMs(), 8000);
        int readTimeout = Math.min(properties.getReadTimeoutMs(), 5000);
        SafeHttpRequest request = new SafeHttpRequest("GET", trimmedUrl, headers, null,
                properties.getMaxImageBytes(), properties.getConnectTimeoutMs(), readTimeout, totalTimeout);
        SafeHttpResponse response;
        try {
            response = safeHttpClient.execute(request);
        } catch (OutboundRequestException e) {
            if (e.getKind() == OutboundRequestException.Kind.BLOCKED
                    || e.getKind() == OutboundRequestException.Kind.TOO_LARGE) {
                throw new BusinessException(ReaderErrorCode.IMAGE_PROXY_BLOCKED, e.getMessage());
            }
            throw new BusinessException(ReaderErrorCode.IMAGE_PROXY_FAILED, e.getMessage());
        }
        if (response.status() < 200 || response.status() >= 300) {
            throw new BusinessException(ReaderErrorCode.IMAGE_PROXY_FAILED, "HTTP " + response.status());
        }
        String contentType = response.contentType();
        String baseType = contentType == null ? "" : contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!baseType.startsWith("image/") || "image/svg+xml".equals(baseType)) {
            throw new BusinessException(ReaderErrorCode.IMAGE_PROXY_BLOCKED, "non-image content type");
        }
        String ext = switch (baseType) {
            case "image/jpeg", "image/jpg" -> "jpg";
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            default -> null;
        };
        if (ext == null) {
            throw new BusinessException(ReaderErrorCode.IMAGE_PROXY_BLOCKED, "unsupported image type");
        }
        byte[] body = response.body();
        if (body == null || body.length == 0) {
            throw new BusinessException(ReaderErrorCode.IMAGE_PROXY_FAILED, "empty image body");
        }
        byte[] header = Arrays.copyOf(body, Math.min(FileMagicNumberDetector.headerSize(), body.length));
        if (!FileMagicNumberDetector.isConsistent(ext, header)) {
            throw new BusinessException(ReaderErrorCode.IMAGE_PROXY_BLOCKED, "image content mismatch");
        }
        putCached(cacheKey, new ImageData(body, baseType));
        return new ImageData(body, baseType);
    }

    private synchronized ImageData getCached(String key) {
        CacheEntry entry = cache.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt() < System.currentTimeMillis()) {
            cache.remove(key);
            return null;
        }
        return new ImageData(entry.bytes(), entry.contentType());
    }

    private synchronized void putCached(String key, ImageData data) {
        long expiresAt = System.currentTimeMillis()
                + Math.max(1, properties.getImageCacheTtlMinutes()) * 60_000L;
        cache.put(key, new CacheEntry(data.bytes(), data.contentType(), expiresAt));
        int maxEntries = Math.max(8, properties.getImageCacheMaxEntries());
        if (cache.size() > maxEntries) {
            Iterator<String> iterator = cache.keySet().iterator();
            while (cache.size() > maxEntries && iterator.hasNext()) {
                iterator.next();
                iterator.remove();
            }
        }
    }
}
