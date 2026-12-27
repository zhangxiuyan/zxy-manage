package xyz.zhangxiuyan.manage.reader.source;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 受控出站响应。
 */
public record SafeHttpResponse(
        int status,
        Map<String, List<String>> headers,
        byte[] body,
        String finalUrl,
        String contentType,
        String charset
) {

    public String header(String name) {
        List<String> values = headers.get(name.toLowerCase(Locale.ROOT));
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    /**
     * 解码响应体：优先使用响应头/书源声明的 charset；否则尝试 UTF-8，非法时回退 GB18030。
     */
    public String bodyAsString() {
        if (body == null || body.length == 0) {
            return "";
        }
        if (charset != null && !charset.isBlank()) {
            try {
                Charset cs = Charset.forName(charset.trim());
                return new String(body, cs);
            } catch (Exception ignored) {
                // fall through to heuristics
            }
        }
        String utf8 = decodeStrict(StandardCharsets.UTF_8);
        if (utf8 != null) {
            return utf8;
        }
        try {
            return new String(body, Charset.forName("GB18030"));
        } catch (Exception e) {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    public String decodeWith(String preferredCharset) {
        if (preferredCharset != null && !preferredCharset.isBlank()) {
            try {
                Charset cs = Charset.forName(preferredCharset.trim());
                String strict = decodeStrict(cs);
                if (strict != null) {
                    return strict;
                }
                return new String(body, cs);
            } catch (Exception ignored) {
                // fall through
            }
        }
        return bodyAsString();
    }

    private String decodeStrict(Charset charset) {
        try {
            return charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(body))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }
}
