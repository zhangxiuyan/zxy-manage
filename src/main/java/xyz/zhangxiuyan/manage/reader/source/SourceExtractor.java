package xyz.zhangxiuyan.manage.reader.source;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import xyz.zhangxiuyan.manage.config.xss.sanitizer.HtmlSanitizers;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 以书源规则从响应文档中提取搜索结果、书籍详情、目录与正文，并对正文做 URL 绝对值化与 HTML 清洗。
 */
public final class SourceExtractor {

    private SourceExtractor() {
    }

    public static List<SourceData.SearchItem> extractSearch(SourceDefinition def, ParsedDocument doc) {
        List<Object> contexts = SourceRuleParser.selectContexts(def.ruleSearch.get("bookList"), doc);
        List<SourceData.SearchItem> items = new ArrayList<>();
        for (Object context : contexts) {
            String name = field(def.ruleSearch, "name", doc, context);
            String bookUrl = resolveHttpUrl(doc.baseUrl(), field(def.ruleSearch, "bookUrl", doc, context));
            if (name == null || bookUrl == null) {
                continue;
            }
            items.add(new SourceData.SearchItem(
                    name,
                    field(def.ruleSearch, "author", doc, context),
                    field(def.ruleSearch, "kind", doc, context),
                    field(def.ruleSearch, "wordCount", doc, context),
                    field(def.ruleSearch, "lastChapter", doc, context),
                    field(def.ruleSearch, "intro", doc, context),
                    resolveHttpUrl(doc.baseUrl(), field(def.ruleSearch, "coverUrl", doc, context)),
                    bookUrl));
        }
        return items;
    }

    public static SourceData.BookDetail extractDetail(SourceDefinition def, ParsedDocument doc,
                                                      SourceData.SearchItem searchItem) {
        Map<String, String> rules = def.ruleBookInfo;
        String name = firstNonNull(field(rules, "name", doc, null), searchItem == null ? null : searchItem.bookName());
        String author = firstNonNull(field(rules, "author", doc, null), searchItem == null ? null : searchItem.author());
        String kind = firstNonNull(field(rules, "kind", doc, null), searchItem == null ? null : searchItem.kind());
        String wordCount = firstNonNull(field(rules, "wordCount", doc, null), searchItem == null ? null : searchItem.wordCount());
        String intro = firstNonNull(field(rules, "intro", doc, null), searchItem == null ? null : searchItem.intro());
        String coverUrl = firstNonNull(resolveHttpUrl(doc.baseUrl(), field(rules, "coverUrl", doc, null)),
                searchItem == null ? null : searchItem.coverUrl());
        String lastChapter = firstNonNull(field(rules, "lastChapter", doc, null),
                searchItem == null ? null : searchItem.lastChapter());
        String tocUrl = resolveHttpUrl(doc.baseUrl(), field(rules, "tocUrl", doc, null));
        return new SourceData.BookDetail(name, author, kind, wordCount, intro, coverUrl, tocUrl, lastChapter);
    }

    public static List<SourceData.TocItem> extractToc(SourceDefinition def, ParsedDocument doc) {
        List<Object> contexts = SourceRuleParser.selectContexts(def.ruleToc.get("chapterList"), doc);
        List<SourceData.TocItem> items = new ArrayList<>();
        for (Object context : contexts) {
            String title = field(def.ruleToc, "chapterName", doc, context);
            String url = resolveHttpUrl(doc.baseUrl(), field(def.ruleToc, "chapterUrl", doc, context));
            if (url == null) {
                continue;
            }
            items.add(new SourceData.TocItem(title == null ? "未命名章节" : title, url));
        }
        return items;
    }

    /**
     * 提取并清洗章节正文：相对资源 URL 绝对值化 → 去除危险资源 → OWASP Sanitizer 白名单清洗。
     */
    public static String extractContent(SourceDefinition def, ParsedDocument doc) {
        String rule = def.ruleContent.get("content");
        if (rule == null || rule.isBlank()) {
            throw new BusinessException(ReaderErrorCode.RULE_UNSUPPORTED);
        }
        String raw = SourceRuleParser.extract(rule, doc, null);
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return cleanChapterHtml(raw, doc.baseUrl());
    }

    public static String cleanChapterHtml(String rawHtml, String baseUrl) {
        Document fragment = Jsoup.parseBodyFragment(rawHtml, baseUrl == null ? "" : baseUrl);
        for (Element img : fragment.select("img[src]")) {
            String src = img.attr("src").trim();
            if (src.toLowerCase(Locale.ROOT).startsWith("data:")) {
                img.removeAttr("src");
                continue;
            }
            String abs = img.absUrl("src");
            if (abs.isEmpty() || !(abs.startsWith("http://") || abs.startsWith("https://"))) {
                img.removeAttr("src");
            } else {
                img.attr("src", abs);
            }
        }
        fragment.select("img:not([src])").remove();
        for (Element a : fragment.select("a[href]")) {
            String abs = a.absUrl("href");
            if (abs.isEmpty() || !(abs.startsWith("http://") || abs.startsWith("https://")
                    || abs.startsWith("mailto:"))) {
                a.removeAttr("href");
            } else {
                a.attr("href", abs);
            }
        }
        String html = fragment.body().html();
        return HtmlSanitizers.allowChapterContent(html);
    }

    private static String field(Map<String, String> rules, String key, ParsedDocument doc, Object context) {
        String rule = rules.get(key);
        if (rule == null || rule.isBlank()) {
            return null;
        }
        return SourceRuleParser.extract(rule, doc, context);
    }

    public static String resolveHttpUrl(String baseUrl, String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String resolved = trimmed;
        if (!trimmed.toLowerCase(Locale.ROOT).startsWith("http://")
                && !trimmed.toLowerCase(Locale.ROOT).startsWith("https://")) {
            if (baseUrl == null || baseUrl.isBlank()) {
                return null;
            }
            try {
                resolved = URI.create(baseUrl).resolve(trimmed).toString();
            } catch (Exception e) {
                return null;
            }
        }
        String lower = resolved.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return null;
        }
        return resolved;
    }

    private static String firstNonNull(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
}
