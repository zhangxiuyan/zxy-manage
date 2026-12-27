package xyz.zhangxiuyan.manage.config.xss.jackson;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy.Policy;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("XssStringDeserializer")
class XssStringDeserializerTest {

    private ObjectMapper mapperWith(Policy policy) {
        SimpleModule m = new SimpleModule();
        m.addDeserializer(String.class, new XssStringDeserializer(policy));
        return new ObjectMapper().registerModule(m);
    }

    @Test
    @DisplayName("stripHtml_removesTags")
    void stripHtml_removesTags() throws Exception {
        String out = mapperWith(Policy.STRIP_HTML).readValue("\"<b>hi</b>\"", String.class);
        assertThat(out).doesNotContain("<").contains("hi");
    }

    @Test
    @DisplayName("richText_keepsAllowedTags")
    void richText_keepsAllowedTags() throws Exception {
        String out = mapperWith(Policy.RICH_TEXT).readValue("\"<b>hi</b><script>x</script>\"", String.class);
        assertThat(out).contains("<b>hi</b>").doesNotContain("script");
    }

    @Test
    @DisplayName("urlEncode_encodesSpace")
    void urlEncode_encodesSpace() throws Exception {
        String out = mapperWith(Policy.URL_ENCODE).readValue("\"a b\"", String.class);
        assertThat(out).isEqualTo("a+b");
    }

    @Test
    @DisplayName("none_passthrough")
    void none_passthrough() throws Exception {
        String raw = "<b>密文$$$</b>";
        String out = mapperWith(Policy.NONE).readValue("\"" + raw + "\"", String.class);
        assertThat(out).isEqualTo(raw);
    }

    @Test
    @DisplayName("nullValue_returnsNull")
    void nullValue_returnsNull() throws Exception {
        String out = mapperWith(Policy.STRIP_HTML).readValue("null", String.class);
        assertThat(out).isNull();
    }
}
