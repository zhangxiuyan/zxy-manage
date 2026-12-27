package xyz.zhangxiuyan.manage.reader.source;

import java.util.Map;

/**
 * 受控出站请求参数。
 */
public record SafeHttpRequest(
        String method,
        String url,
        Map<String, String> headers,
        byte[] body,
        int maxResponseBytes,
        Integer connectTimeoutMs,
        Integer readTimeoutMs,
        Integer totalTimeoutMs
) {
    public static SafeHttpRequest get(String url, Map<String, String> headers, int maxResponseBytes) {
        return new SafeHttpRequest("GET", url, headers, null, maxResponseBytes, null, null, null);
    }
}
