package xyz.zhangxiuyan.manage.reader.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class EpubMetadataExtractorTest {

    private static final String CONTAINER_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
              <rootfiles>
                <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
              </rootfiles>
            </container>
            """;

    private static final String OPF_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
              <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                <dc:title>测试书名</dc:title>
                <dc:creator>测试作者</dc:creator>
                <meta name="cover" content="cover-img"/>
              </metadata>
              <manifest>
                <item id="cover-img" href="images/cover.png" media-type="image/png"/>
              </manifest>
            </package>
            """;

    @Test
    @DisplayName("解析 OPF 提取书名、作者与封面")
    void extractsTitleAuthorAndCover() throws IOException {
        byte[] coverBytes = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("mimetype", "application/epub+zip".getBytes(StandardCharsets.UTF_8));
        entries.put("META-INF/container.xml", CONTAINER_XML.getBytes(StandardCharsets.UTF_8));
        entries.put("OEBPS/content.opf", OPF_XML.getBytes(StandardCharsets.UTF_8));
        entries.put("OEBPS/images/cover.png", coverBytes);

        MockMultipartFile epub = new MockMultipartFile("file", "sample.epub",
                "application/epub+zip", zip(entries));

        EpubMetadataExtractor.EpubMetadata metadata = EpubMetadataExtractor.extract(epub);

        assertThat(metadata.title()).isEqualTo("测试书名");
        assertThat(metadata.author()).isEqualTo("测试作者");
        assertThat(metadata.coverFileName()).isEqualTo("cover.png");
        assertThat(metadata.coverMimeType()).isEqualTo("image/png");
        assertThat(metadata.coverBytes()).isEqualTo(coverBytes);
    }

    @Test
    @DisplayName("缺少 container.xml 时返回空元数据")
    void returnsEmptyWhenContainerMissing() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("mimetype", "application/epub+zip".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile epub = new MockMultipartFile("file", "sample.epub",
                "application/epub+zip", zip(entries));

        EpubMetadataExtractor.EpubMetadata metadata = EpubMetadataExtractor.extract(epub);

        assertThat(metadata.title()).isNull();
        assertThat(metadata.author()).isNull();
        assertThat(metadata.coverBytes()).isNull();
    }

    @Test
    @DisplayName("带 DOCTYPE/外部实体的 XML 不会解析外部实体（XXE 防护）")
    void rejectsDoctypeXxe() throws IOException {
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE container [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <container><rootfiles><rootfile full-path="&xxe;"/></rootfiles></container>
                """;
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("mimetype", "application/epub+zip".getBytes(StandardCharsets.UTF_8));
        entries.put("META-INF/container.xml", xxe.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile epub = new MockMultipartFile("file", "xxe.epub",
                "application/epub+zip", zip(entries));

        EpubMetadataExtractor.EpubMetadata metadata = EpubMetadataExtractor.extract(epub);

        assertThat(metadata.title()).isNull();
        assertThat(metadata.coverBytes()).isNull();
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
