package xyz.zhangxiuyan.manage.config.xss.sanitizer;

import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * XSS 相关的原子清洗函数。无状态、线程安全。
 */
public final class HtmlSanitizers {

    private static final PolicyFactory TEXT_ONLY = new HtmlPolicyBuilder().toFactory();

    private static final PolicyFactory BASIC_FORMATTING = new HtmlPolicyBuilder()
            .allowElements("b", "i", "u", "em", "strong", "p", "br",
                    "ul", "ol", "li", "a", "span", "div")
            .allowUrlProtocols("http", "https", "mailto")
            .allowAttributes("href").onElements("a")
            .allowAttributes("class").globally()
            .toFactory();

    /**
     * 在线阅读章节正文：保留常见排版标签与外链图片（仅 http/https），
     * 去除 script/iframe/form/事件属性/javascript: URL 等危险内容。
     */
    private static final PolicyFactory CHAPTER_CONTENT = new HtmlPolicyBuilder()
            .allowElements("p", "br", "div", "span", "a", "img",
                    "h1", "h2", "h3", "h4", "h5", "h6",
                    "ul", "ol", "li", "blockquote", "pre", "code",
                    "strong", "em", "b", "i", "u", "s", "sub", "sup", "hr",
                    "table", "thead", "tbody", "tr", "td", "th",
                    "figure", "figcaption")
            .allowUrlProtocols("http", "https", "mailto")
            .allowAttributes("href", "title").onElements("a")
            .allowAttributes("src", "alt", "title", "width", "height").onElements("img")
            .allowAttributes("colspan", "rowspan").onElements("td", "th")
            .allowAttributes("class").globally()
            .toFactory();

    private HtmlSanitizers() {
    }

    /** 移除所有 HTML 标签，仅保留文本。 */
    public static String stripToText(String input) {
        if (input == null) return null;
        return TEXT_ONLY.sanitize(input);
    }

    /** 保留安全的富文本标签。 */
    public static String allowBasicFormatting(String input) {
        if (input == null) return null;
        return BASIC_FORMATTING.sanitize(input);
    }

    /** 清洗在线阅读章节正文 HTML（白名单标签与 http/https 图片链接）。 */
    public static String allowChapterContent(String input) {
        if (input == null) return null;
        return CHAPTER_CONTENT.sanitize(input);
    }

    /** UTF-8 URL 编码。 */
    public static String urlEncode(String input) {
        if (input == null) return null;
        return URLEncoder.encode(input, StandardCharsets.UTF_8);
    }
}
