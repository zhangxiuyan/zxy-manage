package xyz.zhangxiuyan.manage.reader.util;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * 从 EPUB 的 {@code META-INF/container.xml} 与 OPF 包文档中提取书名、作者与封面。
 * XML 解析禁用 DTD 与外部实体（防 XXE）；提取失败时返回空元数据，由调用方回退为文件名。
 */
@Slf4j
public final class EpubMetadataExtractor {

    private static final int MAX_XML_BYTES = 1024 * 1024;
    private static final int MAX_COVER_BYTES = 5 * 1024 * 1024;
    private static final String CONTAINER_PATH = "META-INF/container.xml";

    public record EpubMetadata(String title, String author, String coverFileName,
                               String coverMimeType, byte[] coverBytes) {
        public static EpubMetadata empty() {
            return new EpubMetadata(null, null, null, null, null);
        }
    }

    private EpubMetadataExtractor() {
    }

    public static EpubMetadata extract(MultipartFile file) {
        try {
            String opfPath = findOpfPath(file);
            if (opfPath == null) {
                return EpubMetadata.empty();
            }
            byte[] opfBytes = readEntry(file, opfPath, MAX_XML_BYTES);
            if (opfBytes == null) {
                return EpubMetadata.empty();
            }
            Document opf = parseXml(opfBytes);
            String title = firstText(opf, "title");
            String author = firstText(opf, "creator");

            String coverHref = findCoverHref(opf);
            String coverFileName = null;
            String coverMimeType = null;
            byte[] coverBytes = null;
            if (coverHref != null) {
                String entryPath = resolvePath(opfPath, coverHref);
                byte[] data = readEntry(file, entryPath, MAX_COVER_BYTES);
                if (data != null && data.length > 0) {
                    coverBytes = data;
                    coverFileName = entryPath.substring(entryPath.lastIndexOf('/') + 1);
                    coverMimeType = guessImageMime(coverFileName);
                }
            }
            return new EpubMetadata(trimToNull(title), trimToNull(author),
                    coverFileName, coverMimeType, coverBytes);
        } catch (Exception e) {
            log.warn("EPUB metadata extraction failed, falling back to defaults: {}", e.getMessage());
            return EpubMetadata.empty();
        }
    }

    private static String findOpfPath(MultipartFile file) throws Exception {
        byte[] containerBytes = readEntry(file, CONTAINER_PATH, MAX_XML_BYTES);
        if (containerBytes == null) {
            return null;
        }
        Document container = parseXml(containerBytes);
        NodeList rootfiles = container.getElementsByTagNameNS("*", "rootfile");
        for (int i = 0; i < rootfiles.getLength(); i++) {
            Node node = rootfiles.item(i);
            if (node instanceof Element element) {
                String path = element.getAttribute("full-path");
                if (path != null && !path.isBlank()) {
                    return path.replace('\\', '/');
                }
            }
        }
        return null;
    }

    private static String firstText(Document doc, String localName) {
        NodeList nodes = doc.getElementsByTagNameNS("*", localName);
        for (int i = 0; i < nodes.getLength(); i++) {
            String text = nodes.item(i).getTextContent();
            if (text != null && !text.isBlank()) {
                return text.trim();
            }
        }
        return null;
    }

    private static String findCoverHref(Document opf) {
        NodeList items = opf.getElementsByTagNameNS("*", "item");
        String coverId = null;
        NodeList metas = opf.getElementsByTagNameNS("*", "meta");
        for (int i = 0; i < metas.getLength(); i++) {
            Node node = metas.item(i);
            if (node instanceof Element meta && "cover".equals(meta.getAttribute("name"))) {
                String content = meta.getAttribute("content");
                if (content != null && !content.isBlank()) {
                    coverId = content.trim();
                    break;
                }
            }
        }
        String epub3Href = null;
        String fallbackHref = null;
        for (int i = 0; i < items.getLength(); i++) {
            Node node = items.item(i);
            if (!(node instanceof Element item)) {
                continue;
            }
            String href = item.getAttribute("href");
            if (href == null || href.isBlank()) {
                continue;
            }
            String mediaType = item.getAttribute("media-type");
            String id = item.getAttribute("id");
            String properties = item.getAttribute("properties");
            if (coverId != null && coverId.equals(id)) {
                return href;
            }
            boolean isImage = mediaType != null && mediaType.toLowerCase(Locale.ROOT).startsWith("image/");
            if (epub3Href == null && properties != null) {
                for (String prop : properties.split("\\s+")) {
                    if ("cover-image".equals(prop)) {
                        epub3Href = href;
                        break;
                    }
                }
            }
            if (fallbackHref == null && isImage && id != null
                    && id.toLowerCase(Locale.ROOT).contains("cover")) {
                fallbackHref = href;
            }
        }
        return epub3Href != null ? epub3Href : fallbackHref;
    }

    private static String resolvePath(String opfPath, String href) {
        String cleaned = href.split("#")[0].split("\\?")[0];
        String decoded = percentDecode(cleaned);
        String dir = opfPath.contains("/") ? opfPath.substring(0, opfPath.lastIndexOf('/')) : "";
        String joined = decoded.startsWith("/")
                ? decoded.substring(1)
                : (dir.isEmpty() ? decoded : dir + "/" + decoded);
        Deque<String> parts = new ArrayDeque<>();
        for (String segment : joined.replace('\\', '/').split("/")) {
            if (segment.isEmpty() || ".".equals(segment)) {
                continue;
            }
            if ("..".equals(segment)) {
                if (!parts.isEmpty()) {
                    parts.removeLast();
                }
            } else {
                parts.addLast(segment);
            }
        }
        return String.join("/", parts);
    }

    private static String percentDecode(String value) {
        try {
            return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    private static byte[] readEntry(MultipartFile file, String path, int maxBytes) throws Exception {
        try (InputStream in = file.getInputStream();
             ZipArchiveInputStream zin = new ZipArchiveInputStream(in)) {
            ZipArchiveEntry entry;
            while ((entry = zin.getNextZipEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName() == null ? "" : entry.getName().replace('\\', '/');
                if (!path.equals(name)) {
                    continue;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = zin.read(buffer)) != -1) {
                    if (out.size() + read > maxBytes) {
                        return null;
                    }
                    out.write(buffer, 0, read);
                }
                return out.toByteArray();
            }
        }
        return null;
    }

    private static Document parseXml(byte[] bytes) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
    }

    private static String guessImageMime(String filename) {
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".gif")) {
            return "image/gif";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > 200 ? trimmed.substring(0, 200) : trimmed;
    }
}
