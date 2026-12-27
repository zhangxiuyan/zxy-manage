package xyz.zhangxiuyan.manage.config.xss.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy.Policy;
import xyz.zhangxiuyan.manage.config.xss.sanitizer.HtmlSanitizers;

import java.io.IOException;

/**
 * 按给定的 {@link Policy} 对 String 值进行清洗。
 */
public class XssStringDeserializer extends JsonDeserializer<String> {

    private final Policy policy;

    public XssStringDeserializer(Policy policy) {
        this.policy = policy;
    }

    @Override
    public String deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        if (p.currentToken() == JsonToken.VALUE_NULL) {
            return null;
        }
        String raw = p.getValueAsString();
        if (raw == null) {
            return null;
        }
        return switch (policy) {
            case NONE -> raw;
            case STRIP_HTML -> HtmlSanitizers.stripToText(raw);
            case RICH_TEXT -> HtmlSanitizers.allowBasicFormatting(raw);
            case URL_ENCODE -> HtmlSanitizers.urlEncode(raw);
        };
    }
}
