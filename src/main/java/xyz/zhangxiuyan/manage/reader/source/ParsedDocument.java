package xyz.zhangxiuyan.manage.reader.source;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.util.Locale;

/**
 * 书源响应文档：按 Content-Type / 内容判断 HTML 或 JSON，懒解析并缓存。
 */
public final class ParsedDocument {

    public static final Configuration JSON_PATH_CONFIG =
            Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS);

    private final String body;
    private final String baseUrl;
    private final boolean json;
    private Document htmlDocument;
    private Object jsonData;
    private boolean jsonParsed;

    public ParsedDocument(String body, String baseUrl, String contentType) {
        this.body = body == null ? "" : body;
        this.baseUrl = baseUrl == null ? "" : baseUrl;
        this.json = detectJson(this.body, contentType);
    }

    private static boolean detectJson(String body, String contentType) {
        if (contentType != null) {
            String lower = contentType.toLowerCase(Locale.ROOT);
            if (lower.contains("json")) {
                return true;
            }
        }
        String trimmed = body.trim();
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            return false;
        }
        try {
            Object parsed = JsonPath.using(JSON_PATH_CONFIG).parse(trimmed).json();
            return parsed instanceof java.util.Map || parsed instanceof java.util.List;
        } catch (Exception e) {
            return false;
        }
    }

    public String body() {
        return body;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public boolean isJson() {
        return json;
    }

    public Document html() {
        if (htmlDocument == null) {
            htmlDocument = Jsoup.parse(body, baseUrl);
        }
        return htmlDocument;
    }

    public Object json() {
        if (!jsonParsed) {
            jsonParsed = true;
            try {
                jsonData = JsonPath.using(JSON_PATH_CONFIG).parse(body).json();
            } catch (Exception e) {
                jsonData = null;
            }
        }
        return jsonData;
    }
}
