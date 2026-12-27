package xyz.zhangxiuyan.manage.config.xss.sanitizer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HtmlSanitizers")
class HtmlSanitizersTest {

    @Test
    @DisplayName("stripToText_removesScript_returnsPlainText")
    void stripToText_removesScript_returnsPlainText() {
        String out = HtmlSanitizers.stripToText("hello<script>alert(1)</script>");
        assertThat(out).doesNotContain("<").doesNotContain("script");
    }

    @Test
    @DisplayName("stripToText_null_returnsNull")
    void stripToText_null_returnsNull() {
        assertThat(HtmlSanitizers.stripToText(null)).isNull();
    }

    @Test
    @DisplayName("allowBasicFormatting_keepsBoldAnchor_stripsScript")
    void allowBasicFormatting_keepsBoldAnchor_stripsScript() {
        String in = "<b>x</b><a href=\"https://a.com\">a</a><script>bad</script>";
        String out = HtmlSanitizers.allowBasicFormatting(in);
        assertThat(out).contains("<b>x</b>").contains("href=\"https://a.com\"").doesNotContain("script");
    }

    @Test
    @DisplayName("urlEncode_encodesSpaceAndChinese")
    void urlEncode_encodesSpaceAndChinese() {
        assertThat(HtmlSanitizers.urlEncode("hello world")).isEqualTo("hello+world");
        assertThat(HtmlSanitizers.urlEncode("中")).isEqualTo("%E4%B8%AD");
    }

    @Test
    @DisplayName("urlEncode_null_returnsNull")
    void urlEncode_null_returnsNull() {
        assertThat(HtmlSanitizers.urlEncode(null)).isNull();
    }
}
