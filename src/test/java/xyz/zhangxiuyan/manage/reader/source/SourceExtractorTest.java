package xyz.zhangxiuyan.manage.reader.source;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SourceExtractorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private SourceDefinition definition(String rules) throws Exception {
        String json = "{\"bookSourceName\":\"测试源\",\"bookSourceUrl\":\"https://example.com\","
                + "\"searchUrl\":\"/search?q={{key}}\""
                + (rules == null ? "" : "," + rules) + "}";
        return SourceDefinition.parse(json, mapper);
    }

    @Test
    @DisplayName("搜索结果提取：相对 bookUrl/coverUrl 解析为绝对地址，过滤缺少 URL 的条目")
    void extractSearch() throws Exception {
        SourceDefinition def = definition("\"ruleSearch\":{\"bookList\":\".item\",\"name\":\".title\","
                + "\"author\":\".author\",\"bookUrl\":\".link@href\",\"coverUrl\":\".cover@src\",\"intro\":\".intro\"}");
        String html = "<div class='item'><h2 class='title'>书一</h2><span class='author'>作者</span>"
                + "<a class='link' href='/book/1'>详情</a><img class='cover' src='https://img.example.com/c.jpg'>"
                + "<p class='intro'>简介</p></div>"
                + "<div class='item'><h2 class='title'>无链接</h2></div>";
        ParsedDocument doc = new ParsedDocument(html, "https://example.com/search?q=x", "text/html");

        List<SourceData.SearchItem> items = SourceExtractor.extractSearch(def, doc);

        assertThat(items).hasSize(1);
        assertThat(items.get(0).bookName()).isEqualTo("书一");
        assertThat(items.get(0).author()).isEqualTo("作者");
        assertThat(items.get(0).bookUrl()).isEqualTo("https://example.com/book/1");
        assertThat(items.get(0).coverUrl()).isEqualTo("https://img.example.com/c.jpg");
    }

    @Test
    @DisplayName("详情提取：解析 tocUrl 相对地址并回退搜索项字段")
    void extractDetail() throws Exception {
        SourceDefinition def = definition("\"ruleBookInfo\":{\"name\":\"h1\",\"author\":\".author\",\"tocUrl\":\".toc@href\"}");
        ParsedDocument doc = new ParsedDocument(
                "<h1>详情书名</h1><a class='toc' href='/toc/1'>目录</a>",
                "https://example.com/book/1", "text/html");
        SourceData.SearchItem searchItem = new SourceData.SearchItem("搜索书名", "搜索作者", null, null, null, null, null, "https://example.com/book/1");

        SourceData.BookDetail detail = SourceExtractor.extractDetail(def, doc, searchItem);

        assertThat(detail.name()).isEqualTo("详情书名");
        assertThat(detail.author()).isEqualTo("搜索作者");
        assertThat(detail.tocUrl()).isEqualTo("https://example.com/toc/1");
    }

    @Test
    @DisplayName("目录提取：解析相对章节 URL")
    void extractToc() throws Exception {
        SourceDefinition def = definition("\"ruleToc\":{\"chapterList\":\".chapter\","
                + "\"chapterName\":\"a\",\"chapterUrl\":\"a@href\"}");
        ParsedDocument doc = new ParsedDocument(
                "<div class='chapter'><a href='c1.html'>第一章</a></div><div class='chapter'><a href='c2.html'>第二章</a></div>",
                "https://example.com/toc/1", "text/html");

        List<SourceData.TocItem> items = SourceExtractor.extractToc(def, doc);

        assertThat(items).hasSize(2);
        assertThat(items.get(0).title()).isEqualTo("第一章");
        assertThat(items.get(0).url()).isEqualTo("https://example.com/toc/c1.html");
    }

    @Test
    @DisplayName("正文提取：sanitize 去除脚本/事件属性/javascript 链接，保留图片并解析为绝对地址")
    void extractContentSanitized() throws Exception {
        SourceDefinition def = definition("\"ruleContent\":{\"content\":\"#content@html\"}");
        String html = "<div id='content'><script>alert(1)</script>"
                + "<p onclick='evil()'>正文段落一</p>"
                + "<img src='../img/pic.png' onerror='evil()'>"
                + "<a href='javascript:alert(1)'>恶意链接</a>"
                + "<a href='/next'>正常链接</a>"
                + "<iframe src='https://evil.example.com'></iframe></div>";
        ParsedDocument doc = new ParsedDocument(html, "https://example.com/chapter/1.html", "text/html");

        String content = SourceExtractor.extractContent(def, doc);

        assertThat(content).contains("正文段落一");
        assertThat(content).doesNotContain("<script");
        assertThat(content).doesNotContain("onclick");
        assertThat(content).doesNotContain("onerror");
        assertThat(content).doesNotContain("javascript:");
        assertThat(content).doesNotContain("<iframe");
        assertThat(content).contains("https://example.com/img/pic.png");
        assertThat(content).contains("https://example.com/next");
    }
}
