package xyz.zhangxiuyan.manage.utils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Content-Disposition 响应头构造工具。
 * <p>
 * 按 RFC 6266 / RFC 5987 同时输出：
 * <ul>
 *   <li>{@code filename="..."}：仅含可见 ASCII 的兼容回退值（Tomcat 拒绝 > 0xFF 的字符会被移除整个头）</li>
 *   <li>{@code filename*=UTF-8''...}：百分号编码的完整 UTF-8 文件名</li>
 * </ul>
 */
public final class ContentDispositionUtils {

    private ContentDispositionUtils() {
    }

    public static String build(String fileName, boolean inline) {
        String name = (fileName == null || fileName.isBlank()) ? "file" : fileName;
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A");
        return (inline ? "inline" : "attachment") + "; filename=\"" + asciiFallback(name)
                + "\"; filename*=UTF-8''" + encoded;
    }

    private static String asciiFallback(String name) {
        String sanitized = name.replaceAll("[^\\x20-\\x7E]", "_")
                .replaceAll("[\\\\\"/\\r\\n\\t]", "_")
                .trim();
        if (sanitized.replace("_", "").isEmpty()) {
            int dot = name.lastIndexOf('.');
            String ext = dot >= 0 ? name.substring(dot + 1) : "";
            return ext.matches("[A-Za-z0-9]{1,10}") ? "file." + ext : "file";
        }
        return sanitized;
    }
}
