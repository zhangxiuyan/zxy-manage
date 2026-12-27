package xyz.zhangxiuyan.manage.reader.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 解析后的书源定义（基于 Legado JSON 的支持子集）。
 */
public final class SourceDefinition {

    private static final List<String> RULE_SECTIONS = List.of("ruleSearch", "ruleBookInfo", "ruleToc", "ruleContent");

    public final JsonNode raw;
    public final String name;
    public final String bookSourceUrl;
    public final String groupName;
    public final String charset;
    public final int priority;
    public final boolean enabled;
    public final Map<String, String> headers;
    public final String searchUrl;
    public final Map<String, String> ruleSearch;
    public final Map<String, String> ruleBookInfo;
    public final Map<String, String> ruleToc;
    public final Map<String, String> ruleContent;
    public final List<String> warnings;

    private SourceDefinition(JsonNode raw, String name, String bookSourceUrl, String groupName,
                             String charset, int priority, boolean enabled, Map<String, String> headers,
                             String searchUrl, Map<String, String> ruleSearch, Map<String, String> ruleBookInfo,
                             Map<String, String> ruleToc, Map<String, String> ruleContent, List<String> warnings) {
        this.raw = raw;
        this.name = name;
        this.bookSourceUrl = bookSourceUrl;
        this.groupName = groupName;
        this.charset = charset;
        this.priority = priority;
        this.enabled = enabled;
        this.headers = headers;
        this.searchUrl = searchUrl;
        this.ruleSearch = ruleSearch;
        this.ruleBookInfo = ruleBookInfo;
        this.ruleToc = ruleToc;
        this.ruleContent = ruleContent;
        this.warnings = warnings;
    }

    public static SourceDefinition parse(String rawJson, ObjectMapper mapper) {
        try {
            JsonNode node = mapper.readTree(rawJson);
            return fromJson(node, mapper);
        } catch (Exception e) {
            throw new IllegalArgumentException("invalid source json");
        }
    }

    public static SourceDefinition fromJson(JsonNode node, ObjectMapper mapper) {
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException("source json must be an object");
        }
        String name = text(node, "bookSourceName");
        String url = text(node, "bookSourceUrl");
        String group = text(node, "bookSourceGroup");
        String charset = text(node, "charset");
        int priority = 0;
        if (node.has("weight") && node.get("weight").isNumber()) {
            priority = node.get("weight").asInt();
        } else if (node.has("customOrder") && node.get("customOrder").isNumber()) {
            priority = node.get("customOrder").asInt();
        }
        boolean enabled = !node.has("enabled") || node.get("enabled").asBoolean(true);
        Map<String, String> headers = parseHeaders(node.get("header"), mapper);
        String searchUrl = text(node, "searchUrl");
        return new SourceDefinition(node, name, url, group, charset, priority, enabled, headers, searchUrl,
                toStringMap(node.get("ruleSearch")),
                toStringMap(node.get("ruleBookInfo")),
                toStringMap(node.get("ruleToc")),
                toStringMap(node.get("ruleContent")),
                SourceRuleUnsupportedDetector.warnings(node));
    }

    public Map<String, String> rules(String section) {
        return switch (section) {
            case "ruleSearch" -> ruleSearch;
            case "ruleBookInfo" -> ruleBookInfo;
            case "ruleToc" -> ruleToc;
            case "ruleContent" -> ruleContent;
            default -> Map.of();
        };
    }

    public static List<String> ruleSections() {
        return RULE_SECTIONS;
    }

    private static Map<String, String> parseHeaders(JsonNode headerNode, ObjectMapper mapper) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (headerNode == null || headerNode.isNull()) {
            return headers;
        }
        JsonNode obj = headerNode;
        if (headerNode.isTextual()) {
            String text = headerNode.asText();
            if (text.isBlank()) {
                return headers;
            }
            try {
                obj = mapper.readTree(text);
            } catch (Exception e) {
                return headers;
            }
        }
        if (obj != null && obj.isObject()) {
            obj.fields().forEachRemaining(entry -> {
                JsonNode value = entry.getValue();
                if (value != null && !value.isNull()) {
                    headers.put(entry.getKey(), value.asText());
                }
            });
        }
        return headers;
    }

    private static Map<String, String> toStringMap(JsonNode node) {
        Map<String, String> map = new LinkedHashMap<>();
        if (node == null || !node.isObject()) {
            return map;
        }
        node.fields().forEachRemaining(entry -> {
            JsonNode value = entry.getValue();
            if (value != null && !value.isNull()) {
                String text = value.isTextual() ? value.asText() : value.toString();
                if (!text.isBlank()) {
                    map.put(entry.getKey(), text);
                }
            }
        });
        return map;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
