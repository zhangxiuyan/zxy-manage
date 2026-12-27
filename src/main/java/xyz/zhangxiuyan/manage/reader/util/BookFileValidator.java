package xyz.zhangxiuyan.manage.reader.util;

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.springframework.web.multipart.MultipartFile;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.infra.file.FileMagicNumberDetector;
import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

/**
 * 电子书上传校验：扩展名白名单、文件大小上限、魔数一致性，以及 EPUB/DOCX 的 ZIP 安全扫描
 * （条目数、解压总量、单条目压缩比、加密条目、路径穿越、EPUB 结构与 mimetype）。
 */
public final class BookFileValidator {

    public static final Set<String> SUPPORTED_EXTENSIONS = Set.of("epub", "pdf", "txt", "docx", "md");

    public static final int MAX_ARCHIVE_ENTRIES = 5000;
    public static final long MAX_EXPANDED_BYTES = 500L * 1024 * 1024;
    public static final int MAX_COMPRESSION_RATIO = 100;

    private static final Map<String, Long> MAX_SIZES = Map.of(
            "pdf", 200L * 1024 * 1024,
            "epub", 100L * 1024 * 1024,
            "docx", 100L * 1024 * 1024,
            "txt", 50L * 1024 * 1024,
            "md", 50L * 1024 * 1024
    );

    private static final Map<String, String> MIME_TYPES = Map.of(
            "epub", "application/epub+zip",
            "pdf", "application/pdf",
            "txt", "text/plain",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "md", "text/markdown"
    );

    private BookFileValidator() {
    }

    /**
     * 校验上传文件，返回小写扩展名；校验失败抛出带错误码的 {@link BusinessException}。
     */
    public static String validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ReaderErrorCode.BOOK_FILE_REQUIRED);
        }
        String ext = extractExtension(file.getOriginalFilename());
        if (!SUPPORTED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(ReaderErrorCode.BOOK_FORMAT_UNSUPPORTED);
        }
        long maxSize = MAX_SIZES.get(ext);
        if (file.getSize() > maxSize) {
            throw new BusinessException(ReaderErrorCode.BOOK_FILE_TOO_LARGE);
        }
        byte[] header = readHeader(file);
        if (!signatureMatches(ext, header)) {
            throw new BusinessException(ReaderErrorCode.BOOK_FILE_SIGNATURE_INVALID);
        }
        if ("epub".equals(ext) || "docx".equals(ext)) {
            validateArchive(file, "epub".equals(ext));
        }
        return ext;
    }

    public static String formatOf(String ext) {
        if ("md".equals(ext)) {
            return ReaderConstants.FORMAT_MARKDOWN;
        }
        return ext;
    }

    public static String mimeTypeOf(String ext) {
        return MIME_TYPES.getOrDefault(ext, "application/octet-stream");
    }

    public static String extractExtension(String filename) {
        if (filename == null) {
            return "";
        }
        String name = filename;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase();
    }

    public static String titleFromFilename(String originalFilename) {
        String name = originalFilename == null ? "" : originalFilename;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        name = name.trim();
        if (name.isEmpty()) {
            return "未命名书籍";
        }
        return name.length() > 200 ? name.substring(0, 200) : name;
    }

    private static boolean signatureMatches(String ext, byte[] header) {
        return switch (ext) {
            case "pdf" -> FileMagicNumberDetector.isConsistent("pdf", header);
            case "docx" -> FileMagicNumberDetector.isConsistent("docx", header);
            case "txt" -> FileMagicNumberDetector.isConsistent("txt", header);
            case "md" -> FileMagicNumberDetector.isConsistent("txt", header);
            case "epub" -> FileMagicNumberDetector.isConsistent("zip", header);
            default -> false;
        };
    }

    private static byte[] readHeader(MultipartFile file) {
        byte[] header = new byte[FileMagicNumberDetector.headerSize()];
        try (InputStream in = file.getInputStream()) {
            int read = in.read(header);
            if (read < header.length) {
                header = Arrays.copyOf(header, Math.max(read, 0));
            }
        } catch (IOException e) {
            throw new BusinessException(ReaderErrorCode.BOOK_UPLOAD_FAILED);
        }
        return header;
    }

    private static void validateArchive(MultipartFile file, boolean epub) {
        int entryCount = 0;
        long expandedTotal = 0;
        boolean hasMimetype = false;
        boolean mimetypeValid = false;
        boolean hasContainer = false;
        byte[] buffer = new byte[8192];
        try (ZipArchiveInputStream zin = new ZipArchiveInputStream(file.getInputStream())) {
            ZipArchiveEntry entry;
            while ((entry = zin.getNextZipEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ARCHIVE_ENTRIES) {
                    throw new BusinessException(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE);
                }
                String name = entry.getName();
                if (name == null || isUnsafeEntryName(name)) {
                    throw new BusinessException(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE);
                }
                if (entry.getGeneralPurposeBit() != null && entry.getGeneralPurposeBit().usesEncryption()) {
                    throw new BusinessException(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE);
                }
                if (entry.isDirectory()) {
                    continue;
                }

                String normalized = name.replace('\\', '/');
                boolean isMimetype = epub && "mimetype".equals(normalized);
                boolean isContainer = epub && "META-INF/container.xml".equals(normalized);
                if (isMimetype) {
                    hasMimetype = true;
                }
                if (isContainer) {
                    hasContainer = true;
                }

                ByteArrayOutputStream mimetypeOut = isMimetype ? new ByteArrayOutputStream(64) : null;
                long entryBytes = 0;
                int read;
                while ((read = zin.read(buffer)) != -1) {
                    entryBytes += read;
                    expandedTotal += read;
                    if (expandedTotal > MAX_EXPANDED_BYTES) {
                        throw new BusinessException(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE);
                    }
                    if (mimetypeOut != null && mimetypeOut.size() < 64) {
                        mimetypeOut.write(buffer, 0, Math.min(read, 64 - mimetypeOut.size()));
                    }
                    long compressed = entry.getCompressedSize() > 0
                            ? entry.getCompressedSize() : zin.getCompressedCount();
                    if (compressed > 0 && entryBytes > compressed * MAX_COMPRESSION_RATIO) {
                        throw new BusinessException(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE);
                    }
                }
                if (mimetypeOut != null) {
                    String mt = mimetypeOut.toString(StandardCharsets.UTF_8).trim();
                    mimetypeValid = "application/epub+zip".equals(mt);
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException(ReaderErrorCode.BOOK_ARCHIVE_UNSAFE);
        }

        if (epub && (!hasMimetype || !mimetypeValid || !hasContainer)) {
            throw new BusinessException(ReaderErrorCode.BOOK_EPUB_INVALID);
        }
    }

    private static boolean isUnsafeEntryName(String name) {
        String normalized = name.replace('\\', '/');
        if (normalized.startsWith("/")) {
            return true;
        }
        if (normalized.length() > 1 && normalized.charAt(1) == ':' && Character.isLetter(normalized.charAt(0))) {
            return true;
        }
        for (String segment : normalized.split("/")) {
            if ("..".equals(segment)) {
                return true;
            }
        }
        return false;
    }
}
