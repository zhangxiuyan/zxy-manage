package xyz.zhangxiuyan.manage.reader.source;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.service.SourceCacheService;
import xyz.zhangxiuyan.manage.reader.service.SourceExecutionLogService;
import xyz.zhangxiuyan.manage.reader.util.SourceLogSanitizer;

import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 书源引擎：负责请求构造、受限出站（SafeHttpClient + 并发/配额 + 熔断）、
 * 规则提取与脱敏诊断日志。不执行任何 JavaScript 规则。
 */
@Slf4j
@Service
public class SourceEngine {

    private static final Pattern VAR_PATTERN = Pattern.compile("\\{\\{\\s*([A-Za-z0-9_]+)\\s*\\}\\}");

    private final SafeHttpClient safeHttpClient;
    private final ReaderOnlineProperties properties;
    private final SourceRateLimiter rateLimiter;
    private final SourceCacheService cacheService;
    private final SourceExecutionLogService logService;
    private final ObjectMapper objectMapper;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final ConcurrentHashMap<Long, CircuitBreaker> breakers = new ConcurrentHashMap<>();

    public SourceEngine(SafeHttpClient safeHttpClient, ReaderOnlineProperties properties,
                        SourceRateLimiter rateLimiter, SourceCacheService cacheService,
                        SourceExecutionLogService logService, ObjectMapper objectMapper) {
        this.safeHttpClient = safeHttpClient;
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.cacheService = cacheService;
        this.logService = logService;
        this.objectMapper = objectMapper;
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(2)
                .build();
        this.circuitBreakerRegistry = CircuitBreakerRegistry.of(config);
    }

    // ---------------------------------------------------------------- operations

    public List<SourceData.SearchItem> search(Long ownerId, BookSource source, String keyword, int page,
                                              boolean allowDisabled) {
        return execute(ownerId, source, "search", allowDisabled, (def, status) -> {
            RequestSpec spec = buildSearchSpec(def, keyword, page);
            PageFetch fetch = fetchPage(ownerId, source.getId(), def, spec, status);
            return SourceExtractor.extractSearch(def, fetch.doc());
        });
    }

    public SourceData.BookDetail fetchDetail(Long ownerId, BookSource source, String bookUrl,
                                             boolean refresh, boolean allowDisabled) {
        return execute(ownerId, source, "detail", allowDisabled, (def, status) -> {
            String resolvedUrl = SourceExtractor.resolveHttpUrl(def.bookSourceUrl, bookUrl);
            if (resolvedUrl == null) {
                throw new BusinessException(ReaderErrorCode.SOURCE_REQUEST_BLOCKED, "invalid book url");
            }
            String cacheKey = cacheService.metaKey(ownerId, source.getId(), source.getSourceVersion(), "detail", resolvedUrl);
            if (!refresh) {
                String cached = cacheService.getMeta(cacheKey);
                if (cached != null) {
                    try {
                        return objectMapper.readValue(cached, SourceData.BookDetail.class);
                    } catch (Exception ignored) {
                        // ignore corrupt cache
                    }
                }
            }
            PageFetch fetch = fetchPage(ownerId, source.getId(), def, RequestSpec.get(resolvedUrl), status);
            SourceData.BookDetail detail = SourceExtractor.extractDetail(def, fetch.doc(), null);
            cacheValue(cacheKey, detail);
            return detail;
        });
    }

    /**
     * 获取目录：先取详情页（用于解析 tocUrl 与元数据），再抓取目录页。
     */
    public List<SourceData.TocItem> fetchToc(Long ownerId, BookSource source, String bookUrl,
                                             boolean refresh, boolean allowDisabled) {
        return execute(ownerId, source, "toc", allowDisabled, (def, status) -> {
            String resolvedBookUrl = SourceExtractor.resolveHttpUrl(def.bookSourceUrl, bookUrl);
            if (resolvedBookUrl == null) {
                throw new BusinessException(ReaderErrorCode.SOURCE_REQUEST_BLOCKED, "invalid book url");
            }
            SourceData.BookDetail detail = fetchDetail(ownerId, source, resolvedBookUrl, refresh, allowDisabled);
            String tocUrl = detail.tocUrl() != null ? detail.tocUrl() : resolvedBookUrl;
            String cacheKey = cacheService.metaKey(ownerId, source.getId(), source.getSourceVersion(), "toc", tocUrl);
            if (!refresh) {
                String cached = cacheService.getMeta(cacheKey);
                if (cached != null) {
                    try {
                        return objectMapper.readValue(cached, new TypeReference<List<SourceData.TocItem>>() {
                        });
                    } catch (Exception ignored) {
                        // ignore corrupt cache
                    }
                }
            }
            PageFetch fetch = fetchPage(ownerId, source.getId(), def, RequestSpec.get(tocUrl), status);
            List<SourceData.TocItem> items = SourceExtractor.extractToc(def, fetch.doc());
            cacheValue(cacheKey, items);
            return items;
        });
    }

    public String fetchContent(Long ownerId, BookSource source, String chapterUrl, boolean allowDisabled) {
        return execute(ownerId, source, "content", allowDisabled, (def, status) -> {
            String resolvedUrl = SourceExtractor.resolveHttpUrl(def.bookSourceUrl, chapterUrl);
            if (resolvedUrl == null) {
                throw new BusinessException(ReaderErrorCode.SOURCE_REQUEST_BLOCKED, "invalid chapter url");
            }
            PageFetch fetch = fetchPage(ownerId, source.getId(), def, RequestSpec.get(resolvedUrl), status);
            return SourceExtractor.extractContent(def, fetch.doc());
        });
    }

    // ---------------------------------------------------------------- request building

    private RequestSpec buildSearchSpec(SourceDefinition def, String keyword, int page) {
        if (keyword == null || keyword.isBlank()) {
            throw new BusinessException(ReaderErrorCode.SEARCH_KEYWORD_REQUIRED, "search keyword required");
        }
        if (def.searchUrl == null || def.searchUrl.isBlank()) {
            throw new BusinessException(ReaderErrorCode.SOURCE_REQUEST_FAILED, "searchUrl missing");
        }
        String template = def.searchUrl.trim();
        String method = "GET";
        String bodyTemplate = null;
        Map<String, String> extraHeaders = new LinkedHashMap<>();
        int optionIdx = template.lastIndexOf(",{");
        if (optionIdx > 0 && template.endsWith("}")) {
            String optionJson = template.substring(optionIdx + 1);
            try {
                JsonNode option = objectMapper.readTree(optionJson);
                if (option != null && option.isObject()) {
                    if (option.has("method") && option.get("method").isTextual()) {
                        method = option.get("method").asText().toUpperCase(Locale.ROOT);
                    }
                    if (option.has("body") && option.get("body").isTextual()) {
                        bodyTemplate = option.get("body").asText();
                    }
                    JsonNode headersNode = option.get("headers");
                    if (headersNode != null && headersNode.isObject()) {
                        headersNode.fields().forEachRemaining(e -> {
                            if (e.getValue() != null && !e.getValue().isNull()) {
                                extraHeaders.put(e.getKey(), e.getValue().asText());
                            }
                        });
                    }
                    template = template.substring(0, optionIdx).trim();
                }
            } catch (Exception ignored) {
                // 选项 JSON 无效时按普通 URL 处理
            }
        }
        Map<String, String> vars = new HashMap<>();
        vars.put("key", keyword);
        vars.put("searchKey", keyword);
        vars.put("page", String.valueOf(Math.max(1, page)));
        String url = substitute(template, vars, true);
        url = SourceExtractor.resolveHttpUrl(def.bookSourceUrl, url);
        if (url == null) {
            throw new BusinessException(ReaderErrorCode.SOURCE_REQUEST_BLOCKED, "invalid search url");
        }
        byte[] body = null;
        if ("POST".equals(method)) {
            String bodyText = bodyTemplate != null
                    ? substitute(bodyTemplate, vars, false)
                    : "key=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8)
                    + "&page=" + Math.max(1, page);
            body = bodyText.getBytes(charsetOf(def.charset));
        }
        return new RequestSpec(method, url, extraHeaders, body);
    }

    private String substitute(String template, Map<String, String> vars, boolean urlEncode) {
        Matcher matcher = VAR_PATTERN.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = vars.getOrDefault(key, matcher.group(0));
            if (urlEncode && vars.containsKey(key)) {
                value = URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private Charset charsetOf(String name) {
        if (name != null && !name.isBlank()) {
            try {
                return Charset.forName(name.trim());
            } catch (Exception ignored) {
                // fall back
            }
        }
        return StandardCharsets.UTF_8;
    }

    // ---------------------------------------------------------------- fetch + breaker + rate limit

    private PageFetch fetchPage(Long ownerId, Long sourceId, SourceDefinition def, RequestSpec spec,
                                Integer[] statusHolder) {
        return rateLimiter.execute(ownerId, sourceId, () -> withBreaker(sourceId, () -> {
            Map<String, String> headers = new LinkedHashMap<>(def.headers);
            headers.putAll(spec.headers());
            int maxBytes = properties.getMaxHtmlBytes();
            SafeHttpRequest request = new SafeHttpRequest(spec.method(), spec.url(), headers, spec.body(),
                    maxBytes, null, null, null);
            try {
                SafeHttpResponse response = safeHttpClient.execute(request);
                statusHolder[0] = response.status();
                if (response.status() < 200 || response.status() >= 300) {
                    throw new BusinessException(ReaderErrorCode.SOURCE_REQUEST_FAILED,
                            "HTTP " + response.status());
                }
                byte[] bodyBytes = response.body();
                String contentType = response.contentType();
                if (looksJson(contentType, bodyBytes) && bodyBytes.length > properties.getMaxJsonBytes()) {
                    throw new BusinessException(ReaderErrorCode.SOURCE_RESPONSE_TOO_LARGE, "JSON response too large");
                }
                String charset = def.charset != null ? def.charset : response.charset();
                String text = response.decodeWith(charset);
                ParsedDocument doc = new ParsedDocument(text, response.finalUrl(), contentType);
                return new PageFetch(doc, response.status());
            } catch (OutboundRequestException e) {
                if (e.getHttpStatus() != null) {
                    statusHolder[0] = e.getHttpStatus();
                }
                throw mapOutbound(e);
            }
        }));
    }

    private boolean looksJson(String contentType, byte[] body) {
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("json")) {
            return true;
        }
        for (byte b : body) {
            if (b == ' ' || b == '\t' || b == '\r' || b == '\n') {
                continue;
            }
            return b == '{' || b == '[';
        }
        return false;
    }

    private BusinessException mapOutbound(OutboundRequestException e) {
        return switch (e.getKind()) {
            case BLOCKED -> new BusinessException(ReaderErrorCode.SOURCE_REQUEST_BLOCKED, e.getMessage());
            case TOO_LARGE -> new BusinessException(ReaderErrorCode.SOURCE_RESPONSE_TOO_LARGE, e.getMessage());
            case TIMEOUT -> new BusinessException(ReaderErrorCode.SOURCE_REQUEST_TIMEOUT, e.getMessage());
            case NETWORK -> new BusinessException(ReaderErrorCode.SOURCE_REQUEST_FAILED, e.getMessage());
        };
    }

    private <T> T withBreaker(Long sourceId, Callable<T> callable) {
        CircuitBreaker breaker = breakers.computeIfAbsent(sourceId,
                id -> circuitBreakerRegistry.circuitBreaker("source-" + id));
        try {
            return breaker.executeCallable(callable);
        } catch (CallNotPermittedException e) {
            throw new BusinessException(ReaderErrorCode.SOURCE_BUSY, "circuit breaker open");
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ReaderErrorCode.SOURCE_REQUEST_FAILED,
                    "request failed: " + e.getClass().getSimpleName());
        }
    }

    // ---------------------------------------------------------------- operation wrapper + logging

    @FunctionalInterface
    private interface Operation<T> {
        T run(SourceDefinition def, Integer[] statusHolder) throws Exception;
    }

    private <T> T execute(Long ownerId, BookSource source, String operation, boolean allowDisabled,
                          Operation<T> op) {
        long start = System.currentTimeMillis();
        Integer[] status = new Integer[1];
        try {
            if (source == null) {
                throw new BusinessException(ReaderErrorCode.SOURCE_NOT_FOUND);
            }
            if (!allowDisabled && (source.getEnabled() == null || source.getEnabled() != 1)) {
                throw new BusinessException(ReaderErrorCode.SOURCE_DISABLED, "source disabled");
            }
            SourceDefinition def = parseDefinition(source);
            T result = op.run(def, status);
            logService.record(ownerId, source.getId(), operation,
                    System.currentTimeMillis() - start, status[0], null, false);
            return result;
        } catch (BusinessException e) {
            boolean policyBlocked = isPolicyBlocked(e);
            logService.record(ownerId, source == null ? null : source.getId(), operation,
                    System.currentTimeMillis() - start, status[0],
                    SourceLogSanitizer.sanitizeMessage(e.getMessage()), policyBlocked);
            throw e;
        } catch (Exception e) {
            BusinessException mapped = new BusinessException(ReaderErrorCode.SOURCE_REQUEST_FAILED,
                    "operation failed: " + e.getClass().getSimpleName());
            logService.record(ownerId, source == null ? null : source.getId(), operation,
                    System.currentTimeMillis() - start, status[0],
                    SourceLogSanitizer.sanitizeMessage(mapped.getMessage()), false);
            throw mapped;
        }
    }

    private SourceDefinition parseDefinition(BookSource source) {
        try {
            return SourceDefinition.parse(source.getRawJson(), objectMapper);
        } catch (Exception e) {
            throw new BusinessException(ReaderErrorCode.SOURCE_IMPORT_INVALID, "invalid source json");
        }
    }

    private boolean isPolicyBlocked(BusinessException e) {
        Integer code = e.getCode();
        return code != null && (code == ReaderErrorCode.SOURCE_REQUEST_BLOCKED.getCode()
                || code == ReaderErrorCode.SOURCE_RESPONSE_TOO_LARGE.getCode()
                || code == ReaderErrorCode.IMAGE_PROXY_BLOCKED.getCode());
    }

    private void cacheValue(String key, Object value) {
        try {
            cacheService.putMeta(key, objectMapper.writeValueAsString(value));
        } catch (Exception ignored) {
            // cache 失败不影响主流程
        }
    }

    private record RequestSpec(String method, String url, Map<String, String> headers, byte[] body) {
        static RequestSpec get(String url) {
            return new RequestSpec("GET", url, Map.of(), null);
        }
    }

    private record PageFetch(ParsedDocument doc, int status) {
    }
}
