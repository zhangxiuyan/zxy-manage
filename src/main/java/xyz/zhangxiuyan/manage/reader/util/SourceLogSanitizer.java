package xyz.zhangxiuyan.manage.reader.util;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 凭据 / 日志脱敏工具：Cookie、Authorization、token、secret 等不得出现在日志、诊断与错误消息中。
 */
public final class SourceLogSanitizer {

    private static final Set<String> SENSITIVE_HEADERS = Set.of(
            "cookie", "set-cookie", "authorization", "proxy-authorization",
            "token", "x-api-key", "x-auth-token", "x-csrf-token"
    );

    private static final Pattern SENSITIVE_QUERY_PARAM = Pattern.compile(
            "(?i)(^|[&?])(token|key|api_key|apikey|secret|cookie|auth|authorization|session|sessionid|sign|signature|password|passwd|pwd|ticket)=([^&#]*)");

    private static final Pattern SENSITIVE_INLINE = Pattern.compile(
            "(?i)(cookie|set-cookie|authorization|proxy-authorization|token|x-api-key|secret|password|passwd|sessionid)([=:]\\s*)([^\\s;,]+)");

    private static final int MAX_URL_LENGTH = 500;
    private static final int MAX_MESSAGE_LENGTH = 1000;

    private SourceLogSanitizer() {
    }

    public static boolean isSensitiveHeader(String name) {
        return name != null && SENSITIVE_HEADERS.contains(name.toLowerCase(Locale.ROOT));
    }

    public static Map<String, String> sanitizeHeaders(Map<String, String> headers) {
        Map<String, String> result = new LinkedHashMap<>();
        if (headers == null) {
            return result;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            result.put(entry.getKey(), isSensitiveHeader(entry.getKey()) ? "***" : entry.getValue());
        }
        return result;
    }

    public static String sanitizeUrl(String url) {
        if (url == null) {
            return null;
        }
        String sanitized = SENSITIVE_QUERY_PARAM.matcher(url).replaceAll("$1$2=***");
        return truncate(sanitized, MAX_URL_LENGTH);
    }

    public static String sanitizeMessage(String message) {
        if (message == null) {
            return null;
        }
        String sanitized = SENSITIVE_INLINE.matcher(message).replaceAll("$1$2***");
        sanitized = SENSITIVE_QUERY_PARAM.matcher(sanitized).replaceAll("$1$2=***");
        return truncate(sanitized, MAX_MESSAGE_LENGTH);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }
}
