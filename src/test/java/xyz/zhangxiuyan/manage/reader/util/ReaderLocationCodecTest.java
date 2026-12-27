package xyz.zhangxiuyan.manage.reader.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReaderLocationCodecTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("EPUB / PDF / TXT / DOCX / Markdown 位置校验通过")
    void validatesSupportedLocations() throws Exception {
        ReaderLocationCodec.validate("epub", mapper.readTree("{\"cfi\":\"epubcfi(/6/4!/4/2/2[c01]/1:0)\"}"));
        ReaderLocationCodec.validate("pdf", mapper.readTree("{\"page\":3,\"scrollOffset\":0.42}"));
        ReaderLocationCodec.validate("txt", mapper.readTree("{\"charOffset\":1024,\"encoding\":\"utf-8\"}"));
        ReaderLocationCodec.validate("docx", mapper.readTree("{\"anchor\":\"p-3\",\"paragraphIndex\":8,\"charOffset\":0}"));
        ReaderLocationCodec.validate("markdown", mapper.readTree("{\"paragraphIndex\":0}"));
        ReaderLocationCodec.validate("online", mapper.readTree(
                "{\"chapterId\":\"1\",\"chapterUrl\":\"https://example.com/c/1\",\"chapterTitle\":\"第一章\","
                        + "\"chapterIndex\":0,\"paragraphIndex\":2,\"charOffset\":0}"));
    }

    @Test
    @DisplayName("缺少必要字段或类型不支持时校验失败")
    void rejectsInvalidLocations() throws Exception {
        assertInvalid("epub", "{\"cfi\":\"  \"}");
        assertInvalid("pdf", "{\"page\":-1,\"scrollOffset\":0}");
        assertInvalid("pdf", "{\"page\":1}");
        assertInvalid("txt", "{\"charOffset\":-5}");
        assertInvalid("docx", "{}");
        assertInvalid("audio", "{}");
        assertInvalid("epub", "\"not-an-object\"");
        assertInvalid("online", "{\"chapterTitle\":\"缺 URL\"}");
        assertInvalid("online", "{\"chapterUrl\":\"https://example.com/c/1\",\"paragraphIndex\":-1}");
    }

    @Test
    @DisplayName("各格式位置记录序列化/反序列化往返一致")
    void roundTripsTypedLocations() {
        ReaderLocationCodec.EpubLocation epub = new ReaderLocationCodec.EpubLocation("epubcfi(/6/2)");
        assertThat(ReaderLocationCodec.deserialize("epub",
                ReaderLocationCodec.serialize(epub, mapper), mapper)).isEqualTo(epub);

        ReaderLocationCodec.PdfLocation pdf = new ReaderLocationCodec.PdfLocation(12, 0.75);
        assertThat(ReaderLocationCodec.deserialize("pdf",
                ReaderLocationCodec.serialize(pdf, mapper), mapper)).isEqualTo(pdf);

        ReaderLocationCodec.TxtLocation txt = new ReaderLocationCodec.TxtLocation(2048L, "utf-8");
        assertThat(ReaderLocationCodec.deserialize("txt",
                ReaderLocationCodec.serialize(txt, mapper), mapper)).isEqualTo(txt);

        ReaderLocationCodec.TextDocumentLocation text =
                new ReaderLocationCodec.TextDocumentLocation("h-1", 4, 12);
        assertThat(ReaderLocationCodec.deserialize("docx",
                ReaderLocationCodec.serialize(text, mapper), mapper)).isEqualTo(text);
        assertThat(ReaderLocationCodec.deserialize("markdown",
                ReaderLocationCodec.serialize(text, mapper), mapper)).isEqualTo(text);
    }

    private void assertInvalid(String type, String json) throws Exception {
        JsonNode node = mapper.readTree(json);
        assertThatThrownBy(() -> ReaderLocationCodec.validate(type, node))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.PROGRESS_INVALID.getCode()));
    }
}
