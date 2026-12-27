package xyz.zhangxiuyan.manage.config.xss;

/**
 * Servlet 层轻量转义 — 仅供 {@link XssRequestWrapper} 处理 header（RFC 7230 控制字符剥离）。
 * 富文本清洗见 {@link xyz.zhangxiuyan.manage.config.xss.sanitizer.HtmlSanitizers}。
 */
public final class EscapeUtils {

    private EscapeUtils() {}

    public static String escape(String input, EscapeType type) {
        if (input == null) return null;
        return switch (type) {
            case ENCODE_HEADER -> encodeHeader(input);
        };
    }

    /** RFC 7230：Header 值仅保留可见 ASCII (0x20–0x7E)。 */
    private static String encodeHeader(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0, len = input.length(); i < len; i++) {
            char c = input.charAt(i);
            if (c >= 32 && c <= 126) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public enum EscapeType { ENCODE_HEADER }
}
