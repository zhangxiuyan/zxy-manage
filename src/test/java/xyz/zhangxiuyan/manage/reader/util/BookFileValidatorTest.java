package xyz.zhangxiuyan.manage.reader.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookFileValidatorTest {

    @Test
    @DisplayName("空文件被拒绝")
    void rejectsEmptyFile() {
        MockMultipartFile empty = new MockMultipartFile("file", "a.epub", "application/octet-stream", new byte[0]);
        assertThatThrownBy(() -> BookFileValidator.validate(empty))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_FILE_REQUIRED.getCode()));
    }

    @Test
    @DisplayName("不支持的扩展名被拒绝")
    void rejectsUnsupportedExtension() {
        MockMultipartFile mobi = new MockMultipartFile("file", "book.mobi",
                "application/octet-stream", "hello".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> BookFileValidator.validate(mobi))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_FORMAT_UNSUPPORTED.getCode()));
    }

    @Test
    @DisplayName("魔数不匹配的 PDF 被拒绝")
    void rejectsMismatchedSignature() {
        MockMultipartFile fakePdf = new MockMultipartFile("file", "book.pdf",
                "application/pdf", "not a pdf".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> BookFileValidator.validate(fakePdf))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_FILE_SIGNATURE_INVALID.getCode()));
    }

    @Test
    @DisplayName("超过分格式大小上限被拒绝")
    void rejectsOversizedFile() {
        MultipartFile big = mock(MultipartFile.class);
        when(big.isEmpty()).thenReturn(false);
        when(big.getOriginalFilename()).thenReturn("big.pdf");
        when(big.getSize()).thenReturn(201L * 1024 * 1024);
        assertThatThrownBy(() -> BookFileValidator.validate(big))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_FILE_TOO_LARGE.getCode()));
    }

    @Test
    @DisplayName("高压缩比 Zip 炸弹被拒绝")
    void rejectsZipBombByRatio() throws IOException {
        byte[] zeros = new byte[1024 * 1024];
        byte[] zip = zip(ordered("word/document.xml", zeros));
        MockMultipartFile docx = new MockMultipartFile("file", "bomb.docx",
                "application/octet-stream", zip);
        assertThatThrownBy(() -> BookFileValidator.validate(docx))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE.getCode()));
    }

    @Test
    @DisplayName("Zip 路径穿越被拒绝")
    void rejectsPathTraversal() throws IOException {
        byte[] zip = zip(ordered("../evil.txt", "x".getBytes(StandardCharsets.UTF_8)));
        MockMultipartFile docx = new MockMultipartFile("file", "evil.docx",
                "application/octet-stream", zip);
        assertThatThrownBy(() -> BookFileValidator.validate(docx))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE.getCode()));
    }

    @Test
    @DisplayName("条目数超过上限被拒绝")
    void rejectsTooManyEntries() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (int i = 0; i < BookFileValidator.MAX_ARCHIVE_ENTRIES + 1; i++) {
            entries.put("f" + i + ".txt", new byte[]{'a'});
        }
        byte[] zip = zip(entries);
        MockMultipartFile docx = new MockMultipartFile("file", "many.docx",
                "application/octet-stream", zip);
        assertThatThrownBy(() -> BookFileValidator.validate(docx))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE.getCode()));
    }

    @Test
    @DisplayName("缺少 mimetype 的 EPUB 被拒绝")
    void rejectsEpubWithoutMimetype() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/container.xml", "<container/>".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile epub = new MockMultipartFile("file", "bad.epub",
                "application/epub+zip", zip(entries));
        assertThatThrownBy(() -> BookFileValidator.validate(epub))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_EPUB_INVALID.getCode()));
    }

    @Test
    @DisplayName("mimetype 内容错误的 EPUB 被拒绝")
    void rejectsEpubWithWrongMimetype() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("mimetype", "text/plain".getBytes(StandardCharsets.UTF_8));
        entries.put("META-INF/container.xml", "<container/>".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile epub = new MockMultipartFile("file", "bad.epub",
                "application/epub+zip", zip(entries));
        assertThatThrownBy(() -> BookFileValidator.validate(epub))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_EPUB_INVALID.getCode()));
    }

    @Test
    @DisplayName("合法 EPUB 通过校验")
    void acceptsValidEpub() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("mimetype", "application/epub+zip".getBytes(StandardCharsets.UTF_8));
        entries.put("META-INF/container.xml", "<container/>".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile epub = new MockMultipartFile("file", "ok.epub",
                "application/epub+zip", zip(entries));
        assertThat(BookFileValidator.validate(epub)).isEqualTo("epub");
        assertThat(BookFileValidator.formatOf("epub")).isEqualTo("epub");
        assertThat(BookFileValidator.mimeTypeOf("epub")).isEqualTo("application/epub+zip");
    }

    @Test
    @DisplayName("合法 DOCX 通过校验")
    void acceptsValidDocx() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("[Content_Types].xml", "<Types/>".getBytes(StandardCharsets.UTF_8));
        entries.put("word/document.xml", "<w:document/>".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile docx = new MockMultipartFile("file", "ok.docx",
                "application/octet-stream", zip(entries));
        assertThat(BookFileValidator.validate(docx)).isEqualTo("docx");
    }

    @Test
    @DisplayName("TXT / Markdown 文本文件通过校验，含 NUL 的文本被拒绝")
    void acceptsTextFormats() {
        MockMultipartFile txt = new MockMultipartFile("file", "a.txt", "text/plain",
                "hello".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile md = new MockMultipartFile("file", "a.md", "text/markdown",
                "# Title\n\nbody".getBytes(StandardCharsets.UTF_8));
        assertThat(BookFileValidator.validate(txt)).isEqualTo("txt");
        assertThat(BookFileValidator.validate(md)).isEqualTo("md");
        assertThat(BookFileValidator.formatOf("md")).isEqualTo("markdown");

        MockMultipartFile binaryTxt = new MockMultipartFile("file", "bin.txt", "text/plain",
                new byte[]{'a', 0x00, 'b'});
        assertThatThrownBy(() -> BookFileValidator.validate(binaryTxt))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ReaderErrorCode.BOOK_FILE_SIGNATURE_INVALID.getCode()));
    }

    private static Map<String, byte[]> ordered(String key, byte[] value) {
        Map<String, byte[]> map = new LinkedHashMap<>();
        map.put(key, value);
        return map;
    }

    private static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(entry.getValue());
                zos.closeEntry();
            }
        }
        return bos.toByteArray();
    }
}
