package xyz.zhangxiuyan.manage.reader.source;

import com.jayway.jsonpath.JsonPath;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Legado 规则语法的受支持子集解析器（不执行任何 JavaScript）：
 * <ul>
 *   <li>默认 CSS（jsoup），支持 {@code @attr} / {@code @text} / {@code @html} 后缀，默认取文本</li>
 *   <li>{@code @css:}、{@code @xpath:}（jsoup→W3C DOM，无外部实体解析）、{@code @json:}（Jayway JsonPath）</li>
 *   <li>{@code ||} 备选链、{@code &&} 组合、{@code ##regex##replacement} 正则替换</li>
 * </ul>
 * 命中 {@code @js:} / {@code <js>} / {@code java.*} 时抛出 RULE_UNSUPPORTED。
 */
public final class SourceRuleParser {

    private static final int MAX_RULE_LENGTH = 2000;
    private static final int MAX_PATTERN_CACHE = 2000;
    private static final Map<String, Pattern> PATTERN_CACHE = new ConcurrentHashMap<>();

    private SourceRuleParser() {
    }

    /**
     * 抽取单个值（返回首个非空结果）。
     */
    public static String extract(String rule, ParsedDocument doc, Object root) {
        if (rule == null || rule.isBlank()) {
            return null;
        }
        checkRule(rule);
        RuleParts parts = parseParts(rule);
        String core = parts.core().trim();
        String value = null;
        List<String> alternatives = splitBy(core, "||");
        if (alternatives.size() > 1) {
            for (String alt : alternatives) {
                String candidate = evaluateAnd(alt.trim(), doc, root);
                if (candidate != null && !candidate.isBlank()) {
                    value = candidate;
                    break;
                }
            }
        } else {
            value = evaluateAnd(core, doc, root);
        }
        if (value == null) {
            return null;
        }
        if (parts.regex() != null) {
            value = applyRegex(value, parts.regex(), parts.replacement());
        }
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 选取列表上下文（bookList / chapterList）。支持 CSS 选择器与 JSONPath。
     */
    public static List<Object> selectContexts(String listRule, ParsedDocument doc) {
        if (listRule == null || listRule.isBlank()) {
            return List.of();
        }
        checkRule(listRule);
        RuleParts parts = parseParts(listRule);
        String core = parts.core().trim();
        for (String alt : splitBy(core, "||")) {
            List<Object> contexts = selectContextsSingle(alt.trim(), doc);
            if (!contexts.isEmpty()) {
                return contexts;
            }
        }
        return List.of();
    }

    private static void checkRule(String rule) {
        if (rule.length() > MAX_RULE_LENGTH) {
            throw new BusinessException(ReaderErrorCode.RULE_UNSUPPORTED);
        }
        if (SourceRuleUnsupportedDetector.isJsRule(rule)) {
            throw new BusinessException(ReaderErrorCode.RULE_UNSUPPORTED);
        }
    }

    private static String evaluateAnd(String expression, ParsedDocument doc, Object root) {
        if (expression.isEmpty()) {
            return null;
        }
        List<String> parts = splitBy(expression, "&&");
        if (parts.size() > 1) {
            StringBuilder sb = new StringBuilder();
            for (String part : parts) {
                String value = evaluateSingle(part.trim(), doc, root);
                if (value != null && !value.isBlank()) {
                    if (sb.length() > 0) {
                        sb.append('\n');
                    }
                    sb.append(value);
                }
            }
            return sb.length() == 0 ? null : sb.toString();
        }
        return evaluateSingle(expression, doc, root);
    }

    private static String evaluateSingle(String expression, ParsedDocument doc, Object root) {
        String core = expression.trim();
        if (core.isEmpty()) {
            return null;
        }
        checkRule(core);
        String lower = core.toLowerCase(Locale.ROOT);
        if (lower.startsWith("@js:")) {
            throw new BusinessException(ReaderErrorCode.RULE_UNSUPPORTED);
        }
        try {
            if (lower.startsWith("@xpath:")) {
                return evaluateXpath(core.substring("@xpath:".length()).trim(), doc, root);
            }
            if (lower.startsWith("@json:")) {
                return evaluateJson(core.substring("@json:".length()).trim(), doc, root);
            }
            if (lower.startsWith("@css:")) {
                return evaluateCss(core.substring("@css:".length()).trim(), doc, root);
            }
            if (doc.isJson() && !(root instanceof Element)) {
                return evaluateJson(core, doc, root);
            }
            return evaluateCss(core, doc, root);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            return null;
        }
    }

    private static String evaluateCss(String body, ParsedDocument doc, Object root) {
        if (body == null || body.isBlank()) {
            return null;
        }
        Element context;
        if (root instanceof Element element) {
            context = element;
        } else {
            Document html = doc.html();
            context = html.body() != null ? html.body() : html;
        }
        String selector = body.trim();
        String attr = null;
        int at = selector.lastIndexOf('@');
        if (at >= 0) {
            String suffix = selector.substring(at + 1).trim();
            if (!suffix.isEmpty() && suffix.matches("[A-Za-z0-9_\\-]+")) {
                attr = suffix;
                selector = selector.substring(0, at).trim();
            }
        }
        Elements elements = selector.isEmpty() ? new Elements(context) : context.select(selector);
        Element first = elements.first();
        if (first == null) {
            return null;
        }
        String value;
        if (attr == null || "text".equalsIgnoreCase(attr)) {
            value = first.text();
        } else if ("html".equalsIgnoreCase(attr)) {
            value = first.html();
        } else {
            value = first.attr(attr);
        }
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String evaluateJson(String body, ParsedDocument doc, Object root) {
        if (body == null || body.isBlank()) {
            return null;
        }
        Object rootObj = root != null ? root : doc.json();
        if (rootObj == null) {
            return null;
        }
        String path = body.trim();
        if (!path.startsWith("$")) {
            path = path.startsWith("[") ? "$" + path : "$." + path;
        }
        try {
            Object value = JsonPath.using(ParsedDocument.JSON_PATH_CONFIG).parse(rootObj).read(path);
            return toSingleString(value);
        } catch (Exception e) {
            return null;
        }
    }

    private static String evaluateXpath(String body, ParsedDocument doc, Object root) throws Exception {
        if (body == null || body.isBlank()) {
            return null;
        }
        org.jsoup.nodes.Document htmlDoc = doc.html();
        org.jsoup.helper.W3CDom w3cDom = new org.jsoup.helper.W3CDom();
        org.w3c.dom.Document domDoc;
        Node contextNode;
        if (root instanceof Element element && element != htmlDoc) {
            domDoc = w3cDom.fromJsoup(element);
            contextNode = domDoc.getDocumentElement() != null ? domDoc.getDocumentElement() : domDoc;
        } else {
            domDoc = w3cDom.fromJsoup(htmlDoc);
            contextNode = domDoc;
        }
        XPath xpath = XPathFactory.newInstance().newXPath();
        try {
            NodeList nodes = (NodeList) xpath.evaluate(body, contextNode, XPathConstants.NODESET);
            if (nodes != null) {
                for (int i = 0; i < nodes.getLength(); i++) {
                    String value = nodeValue(nodes.item(i));
                    if (value != null && !value.isEmpty()) {
                        return value;
                    }
                }
            }
        } catch (XPathExpressionException ignored) {
            // 非节点集表达式，回退 STRING
        }
        String result = (String) xpath.evaluate(body, contextNode, XPathConstants.STRING);
        if (result == null) {
            return null;
        }
        String trimmed = result.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String nodeValue(Node node) {
        if (node == null) {
            return null;
        }
        String text;
        if (node.getNodeType() == Node.ATTRIBUTE_NODE || node.getNodeType() == Node.TEXT_NODE) {
            text = node.getNodeValue();
        } else {
            text = node.getTextContent();
        }
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static List<Object> selectContextsSingle(String expr, ParsedDocument doc) {
        if (expr.isEmpty()) {
            return List.of();
        }
        String lower = expr.toLowerCase(Locale.ROOT);
        if (lower.startsWith("@js:")) {
            throw new BusinessException(ReaderErrorCode.RULE_UNSUPPORTED);
        }
        boolean jsonRule = lower.startsWith("@json:") || (doc.isJson() && !lower.startsWith("@css:") && !lower.startsWith("@xpath:"));
        if (jsonRule) {
            String path = lower.startsWith("@json:") ? expr.substring(6).trim() : expr.trim();
            if (!path.startsWith("$")) {
                path = path.startsWith("[") ? "$" + path : "$." + path;
            }
            try {
                Object value = JsonPath.using(ParsedDocument.JSON_PATH_CONFIG).parse(doc.json()).read(path);
                if (value instanceof Collection<?> collection) {
                    return new ArrayList<>(collection);
                }
                if (value == null) {
                    return List.of();
                }
                return new ArrayList<>(List.of(value));
            } catch (Exception e) {
                return List.of();
            }
        }
        if (lower.startsWith("@xpath:")) {
            try {
                org.jsoup.helper.W3CDom w3cDom = new org.jsoup.helper.W3CDom();
                org.w3c.dom.Document domDoc = w3cDom.fromJsoup(doc.html());
                NodeList nodes = (NodeList) XPathFactory.newInstance().newXPath()
                        .evaluate(expr.substring(7).trim(), domDoc, XPathConstants.NODESET);
                List<Object> list = new ArrayList<>();
                for (int i = 0; i < nodes.getLength(); i++) {
                    list.add(nodes.item(i));
                }
                return list;
            } catch (Exception e) {
                return List.of();
            }
        }
        String selector = lower.startsWith("@css:") ? expr.substring(5).trim() : expr.trim();
        int at = selector.lastIndexOf('@');
        if (at >= 0) {
            String suffix = selector.substring(at + 1).trim();
            if (!suffix.isEmpty() && suffix.matches("[A-Za-z0-9_\\-]+")) {
                selector = selector.substring(0, at).trim();
            }
        }
        try {
            Document html = doc.html();
            Elements elements = selector.isEmpty()
                    ? (html.body() != null ? html.body().children() : new Elements())
                    : html.select(selector);
            return new ArrayList<>(elements);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static List<String> splitBy(String value, String separator) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        int idx;
        while ((idx = value.indexOf(separator, start)) >= 0) {
            parts.add(value.substring(start, idx));
            start = idx + separator.length();
        }
        parts.add(value.substring(start));
        return parts;
    }

    private static RuleParts parseParts(String rule) {
        int idx = rule.indexOf("##");
        if (idx < 0) {
            return new RuleParts(rule, null, null);
        }
        String core = rule.substring(0, idx);
        String rest = rule.substring(idx + 2);
        int idx2 = rest.indexOf("##");
        if (idx2 >= 0) {
            return new RuleParts(core, rest.substring(0, idx2), rest.substring(idx2 + 2));
        }
        return new RuleParts(core, rest, "");
    }

    private static String applyRegex(String value, String regex, String replacement) {
        if (value == null || regex == null) {
            return value;
        }
        try {
            if (PATTERN_CACHE.size() > MAX_PATTERN_CACHE) {
                PATTERN_CACHE.clear();
            }
            Pattern pattern = PATTERN_CACHE.computeIfAbsent(regex, Pattern::compile);
            return pattern.matcher(value).replaceAll(replacement == null ? "" : replacement);
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    private static String toSingleString(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                String text = toSingleString(item);
                if (text != null) {
                    return text;
                }
            }
            return null;
        }
        if (value instanceof Map<?, ?>) {
            return value.toString();
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private record RuleParts(String core, String regex, String replacement) {
    }
}
