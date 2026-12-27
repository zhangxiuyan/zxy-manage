package xyz.zhangxiuyan.manage.reader.source;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 导入时扫描书源原始 JSON：识别未知字段、JavaScript 规则、探索页、翻页等不支持构造，生成 warnings。
 * 运行时命中 JS 规则由 {@link SourceRuleParser} 返回 RULE_UNSUPPORTED。
 */
public final class SourceRuleUnsupportedDetector {

    private static final Set<String> KNOWN_TOP_LEVEL = Set.of(
            "bookSourceName", "bookSourceUrl", "bookSourceGroup", "bookSourceType",
            "bookSourceComment", "bookSourceClass", "enabled", "enabledExplore",
            "customOrder", "weight", "header", "searchUrl", "charset",
            "ruleSearch", "ruleBookInfo", "ruleToc", "ruleContent", "ruleExplore",
            "exploreUrl", "ruleReview", "ruleBookInfoInit"
    );

    private static final Set<String> SEARCH_FIELDS = Set.of(
            "bookList", "name", "author", "kind", "wordCount", "lastChapter",
            "intro", "coverUrl", "bookUrl", "checkKeyWord");
    private static final Set<String> BOOK_INFO_FIELDS = Set.of(
            "name", "author", "kind", "wordCount", "intro", "coverUrl", "tocUrl", "lastChapter");
    private static final Set<String> TOC_FIELDS = Set.of(
            "chapterList", "chapterName", "chapterUrl", "updateTime", "nextTocUrl");
    private static final Set<String> CONTENT_FIELDS = Set.of(
            "content", "nextContentUrl");

    private static final Pattern JS_PATTERN = Pattern.compile("(?i)@js:|<js|\\bjava\\.|\\beval\\s*\\(");
    private static final Pattern SCRIPT_VAR_PATTERN = Pattern.compile("(?i)\\b(put|get)\\s*\\(");

    private SourceRuleUnsupportedDetector() {
    }

    public static boolean isJsRule(String rule) {
        return rule != null && JS_PATTERN.matcher(rule).find();
    }

    public static boolean hasScriptVar(String rule) {
        return rule != null && SCRIPT_VAR_PATTERN.matcher(rule).find();
    }

    public static List<String> warnings(JsonNode node) {
        Set<String> warnings = new LinkedHashSet<>();
        if (node == null || !node.isObject()) {
            return new ArrayList<>(warnings);
        }
        node.fieldNames().forEachRemaining(field -> {
            if (!KNOWN_TOP_LEVEL.contains(field)) {
                warnings.add("unknown_field:" + field);
            }
        });
        if (node.has("ruleExplore") && isNonEmptyObjectOrText(node.get("ruleExplore"))) {
            warnings.add("unsupported:explore");
        }
        if (node.has("exploreUrl") && isNonBlankText(node.get("exploreUrl"))) {
            warnings.add("unsupported:explore");
        }
        if (node.has("ruleReview") && isNonEmptyObjectOrText(node.get("ruleReview"))) {
            warnings.add("unsupported:review");
        }
        scanSection(node, "ruleSearch", SEARCH_FIELDS, warnings);
        scanSection(node, "ruleBookInfo", BOOK_INFO_FIELDS, warnings);
        scanSection(node, "ruleToc", TOC_FIELDS, warnings);
        scanSection(node, "ruleContent", CONTENT_FIELDS, warnings);

        JsonNode toc = node.get("ruleToc");
        if (toc != null && toc.isObject() && isNonBlankText(toc.get("nextTocUrl"))) {
            warnings.add("unsupported:pagination");
        }
        JsonNode content = node.get("ruleContent");
        if (content != null && content.isObject() && isNonBlankText(content.get("nextContentUrl"))) {
            warnings.add("unsupported:pagination");
        }
        return new ArrayList<>(warnings);
    }

    private static void scanSection(JsonNode root, String sectionName, Set<String> knownFields,
                                    Set<String> warnings) {
        JsonNode section = root.get(sectionName);
        if (section == null || section.isNull()) {
            return;
        }
        if (!section.isObject()) {
            if (section.isTextual() && !section.asText().isBlank()) {
                if (isJsRule(section.asText())) {
                    warnings.add("js_unsupported:" + sectionName);
                } else {
                    warnings.add("unsupported:" + sectionName);
                }
            }
            return;
        }
        section.fields().forEachRemaining(entry -> {
            String field = entry.getKey();
            JsonNode value = entry.getValue();
            if (!knownFields.contains(field)) {
                warnings.add("unknown_field:" + sectionName + "." + field);
            }
            if (value == null || value.isNull()) {
                return;
            }
            String text = value.isTextual() ? value.asText() : value.toString();
            // 不把“不支持的翻页字段”报成 JS 问题（它们已在上面单独标记）
            if (!"nextTocUrl".equals(field) && !"nextContentUrl".equals(field)) {
                if (isJsRule(text)) {
                    warnings.add("js_unsupported:" + sectionName + "." + field);
                } else if (hasScriptVar(text)) {
                    warnings.add("unsupported_script_var:" + sectionName + "." + field);
                }
            }
        });
    }

    private static boolean isNonEmptyObjectOrText(JsonNode node) {
        if (node == null || node.isNull()) {
            return false;
        }
        if (node.isObject()) {
            return node.size() > 0;
        }
        if (node.isTextual()) {
            return !node.asText().isBlank();
        }
        return false;
    }

    private static boolean isNonBlankText(JsonNode node) {
        return node != null && node.isTextual() && !node.asText().isBlank();
    }
}
