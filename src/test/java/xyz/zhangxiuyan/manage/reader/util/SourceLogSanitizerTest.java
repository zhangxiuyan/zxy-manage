package xyz.zhangxiuyan.manage.reader.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SourceLogSanitizerTest {

    @Test
    @DisplayName("敏感请求头值被掩码，普通头保留")
    void masksSensitiveHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Cookie", "sid=secretcookie");
        headers.put("Authorization", "Bearer secret-token");
        headers.put("User-Agent", "UA/1.0");
        headers.put("X-Api-Key", "abc");
        Map<String, String> masked = SourceLogSanitizer.sanitizeHeaders(headers);
        assertThat(masked.get("Cookie")).isEqualTo("***");
        assertThat(masked.get("Authorization")).isEqualTo("***");
        assertThat(masked.get("X-Api-Key")).isEqualTo("***");
        assertThat(masked.get("User-Agent")).isEqualTo("UA/1.0");
    }

    @Test
    @DisplayName("URL 查询参数中的敏感值被掩码，普通参数保留")
    void masksSensitiveQueryParams() {
        String url = "https://example.com/api?key=secretKey&token=abc123&page=2&q=normal";
        String sanitized = SourceLogSanitizer.sanitizeUrl(url);
        assertThat(sanitized).doesNotContain("secretKey").doesNotContain("abc123");
        assertThat(sanitized).contains("key=***").contains("token=***").contains("page=2").contains("q=normal");
    }

    @Test
    @DisplayName("错误消息中的 cookie/token/password 被脱敏并截断")
    void masksMessage() {
        String message = "failed Cookie=sid=abc; token: xyz password=123456";
        String sanitized = SourceLogSanitizer.sanitizeMessage(message);
        assertThat(sanitized).doesNotContain("sid=abc").doesNotContain("xyz").doesNotContain("123456");

        String longMessage = "x".repeat(2000);
        assertThat(SourceLogSanitizer.sanitizeMessage(longMessage)).hasSizeLessThanOrEqualTo(1001);
    }
}
