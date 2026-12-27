package xyz.zhangxiuyan.manage.config.xss.jackson;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy.Policy;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("XssBeanDeserializerModifier")
class XssBeanDeserializerModifierTest {

    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        SimpleModule m = new SimpleModule();
        m.setDeserializerModifier(new XssBeanDeserializerModifier());
        mapper = new ObjectMapper().registerModule(m);
    }

    static class Sample {
        public String defaultField;                                  // 默认 NONE — 透传
        @XssPolicy(Policy.NONE) public String password;              // 显式 NONE — 透传
        @XssPolicy(Policy.STRIP_HTML) public String plainText;       // 显式剥离
        @XssPolicy(Policy.RICH_TEXT) public String content;          // 富文本白名单
        @XssPolicy(Policy.URL_ENCODE) public String link;            // URL 编码
    }

    @Test
    @DisplayName("unannotatedField_defaultNone_passthrough")
    void unannotatedField_defaultNone_passthrough() throws Exception {
        String raw = "<b>x</b>";
        Sample s = mapper.readValue(
                "{\"defaultField\":\"" + raw + "\",\"password\":\"a\",\"plainText\":\"a\",\"content\":\"a\",\"link\":\"a\"}",
                Sample.class);
        assertThat(s.defaultField).isEqualTo(raw);
    }

    @Test
    @DisplayName("noneAnnotated_passthroughPreservesRaw")
    void noneAnnotated_passthroughPreservesRaw() throws Exception {
        String raw = "<b>ENC$$$</b>";
        Sample s = mapper.readValue(
                "{\"defaultField\":\"a\",\"password\":\"" + raw + "\",\"plainText\":\"a\",\"content\":\"a\",\"link\":\"a\"}",
                Sample.class);
        assertThat(s.password).isEqualTo(raw);
    }

    @Test
    @DisplayName("stripHtmlAnnotated_removesTags")
    void stripHtmlAnnotated_removesTags() throws Exception {
        Sample s = mapper.readValue(
                "{\"defaultField\":\"a\",\"password\":\"a\",\"plainText\":\"<b>x</b>\",\"content\":\"a\",\"link\":\"a\"}",
                Sample.class);
        assertThat(s.plainText).doesNotContain("<").contains("x");
    }

    @Test
    @DisplayName("richTextAnnotated_preservesAllowedTags")
    void richTextAnnotated_preservesAllowedTags() throws Exception {
        Sample s = mapper.readValue(
                "{\"defaultField\":\"a\",\"password\":\"a\",\"plainText\":\"a\",\"content\":\"<b>ok</b><script>x</script>\",\"link\":\"a\"}",
                Sample.class);
        assertThat(s.content).contains("<b>ok</b>").doesNotContain("script");
    }

    @Test
    @DisplayName("urlEncodeAnnotated_encodesSpace")
    void urlEncodeAnnotated_encodesSpace() throws Exception {
        Sample s = mapper.readValue(
                "{\"defaultField\":\"a\",\"password\":\"a\",\"plainText\":\"a\",\"content\":\"a\",\"link\":\"a b\"}",
                Sample.class);
        assertThat(s.link).isEqualTo("a+b");
    }

    record RecordSample(@XssPolicy(Policy.NONE) String token, String note) {}

    @Test
    @DisplayName("recordComponent_annotationHonored")
    void recordComponent_annotationHonored() throws Exception {
        String raw = "<x>zzz</x>";
        RecordSample r = mapper.readValue(
                "{\"token\":\"" + raw + "\",\"note\":\"<b>x</b>\"}",
                RecordSample.class);
        assertThat(r.token()).isEqualTo(raw);
        assertThat(r.note()).isEqualTo("<b>x</b>");
    }

    record WithNumber(int age, String name) {}

    @Test
    @DisplayName("nonStringField_notWrapped")
    void nonStringField_notWrapped() throws Exception {
        WithNumber w = mapper.readValue("{\"age\":10,\"name\":\"<b>x</b>\"}", WithNumber.class);
        assertThat(w.age()).isEqualTo(10);
        assertThat(w.name()).isEqualTo("<b>x</b>");
    }
}
