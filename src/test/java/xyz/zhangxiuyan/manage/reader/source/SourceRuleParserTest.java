package xyz.zhangxiuyan.manage.reader.source;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SourceRuleParserTest {

    private static final String HTML = """
            <html><body>
              <div class="item" data-id="1">
                <h2 class="title"> 斗罗大陆 </h2>
                <span class="author">唐家三少</span>
                <a class="link" href="/book/1">详情</a>
                <p class="intro"><b>简介</b>内容</p>
              </div>
              <div class="item" data-id="2">
                <h2 class="title">第二本</h2>
                <span class="author">作者二</span>
                <a class="link" href="/book/2">详情</a>
              </div>
            </body></html>
            """;

    private ParsedDocument htmlDoc() {
        return new ParsedDocument(HTML, "https://example.com/search", "text/html");
    }

    private ParsedDocument jsonDoc() {
        String json = "{\"data\":{\"title\":\"JSON书名\",\"items\":[{\"name\":\"甲\",\"id\":1},{\"name\":\"乙\",\"id\":2}]}}";
        return new ParsedDocument(json, "https://api.example.com/", "application/json");
    }

    @Test
    @DisplayName("CSS 规则：默认文本、@text、@html、@attr 与 @css: 前缀")
    void cssRules() {
        ParsedDocument doc = htmlDoc();
        assertThat(SourceRuleParser.extract(".title", doc, null)).isEqualTo("斗罗大陆");
        assertThat(SourceRuleParser.extract(".title@text", doc, null)).isEqualTo("斗罗大陆");
        assertThat(SourceRuleParser.extract(".intro@html", doc, null)).contains("<b>简介</b>");
        assertThat(SourceRuleParser.extract(".link@href", doc, null)).isEqualTo("/book/1");
        assertThat(SourceRuleParser.extract("@css:.author", doc, null)).isEqualTo("唐家三少");
    }

    @Test
    @DisplayName("CSS 列表上下文选择")
    void cssListContexts() {
        ParsedDocument doc = htmlDoc();
        List<Object> contexts = SourceRuleParser.selectContexts(".item", doc);
        assertThat(contexts).hasSize(2);
        assertThat(SourceRuleParser.extract(".author", doc, contexts.get(1))).isEqualTo("作者二");
    }

    @Test
    @DisplayName("XPath 规则：节点集与字符串表达式；恶意 DOCTYPE 不解析外部实体")
    void xpathRules() {
        ParsedDocument doc = htmlDoc();
        assertThat(SourceRuleParser.extract("@xpath://h2[@class='title']/text()", doc, null))
                .isEqualTo("斗罗大陆");
        assertThat(SourceRuleParser.extract("@xpath:count(//div[@class='item'])", doc, null))
                .isEqualTo("2");

        String xxe = "<!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                + "<html><body><h1>&xxe;</h1></body></html>";
        ParsedDocument malicious = new ParsedDocument(xxe, "https://example.com/", "text/html");
        String result = SourceRuleParser.extract("@xpath://h1", malicious, null);
        assertThat(result == null ? "" : result).doesNotContain("root:");
    }

    @Test
    @DisplayName("JSONPath 规则：单值、列表上下文与子对象字段")
    void jsonRules() {
        ParsedDocument doc = jsonDoc();
        assertThat(SourceRuleParser.extract("@json:$.data.title", doc, null)).isEqualTo("JSON书名");
        assertThat(SourceRuleParser.extract("data.title", doc, null)).isEqualTo("JSON书名");
        List<Object> items = SourceRuleParser.selectContexts("$.data.items[*]", doc);
        assertThat(items).hasSize(2);
        assertThat(SourceRuleParser.extract("name", doc, items.get(0))).isEqualTo("甲");
        assertThat(SourceRuleParser.extract("@json:$.name", doc, items.get(1))).isEqualTo("乙");
    }

    @Test
    @DisplayName("正则替换 ##regex##replacement、|| 备选链与 && 组合")
    void regexAndCombination() {
        ParsedDocument doc = htmlDoc();
        assertThat(SourceRuleParser.extract(".title##\\s+##", doc, null)).isEqualTo("斗罗大陆");
        assertThat(SourceRuleParser.extract(".missing||.author", doc, null)).isEqualTo("唐家三少");
        assertThat(SourceRuleParser.extract(".title&&.author", doc, null)).isEqualTo("斗罗大陆\n唐家三少");
        assertThat(SourceRuleParser.extract(".title##(.)罗(.)##$1$2", doc, null)).isEqualTo("斗大");
    }

    @Test
    @DisplayName("@js: / <js> / java.* 规则抛出 RULE_UNSUPPORTED")
    void rejectsJsRules() {
        ParsedDocument doc = htmlDoc();
        assertUnsupported(() -> SourceRuleParser.extract("@js:result", doc, null));
        assertUnsupported(() -> SourceRuleParser.extract("class.item@js:result", doc, null));
        assertUnsupported(() -> SourceRuleParser.extract("<js>java.url</js>", doc, null));
        assertUnsupported(() -> SourceRuleParser.selectContexts("@js:$.data", doc));
    }

    @Test
    @DisplayName("超长规则被拒绝（解析器输入上限）")
    void rejectsOversizedRule() {
        String longRule = ".title" + "@text".repeat(600);
        assertUnsupported(() -> SourceRuleParser.extract(longRule, htmlDoc(), null));
    }

    private void assertUnsupported(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.RULE_UNSUPPORTED.getCode()));
    }
}
