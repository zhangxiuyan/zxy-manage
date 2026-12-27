package xyz.zhangxiuyan.manage.infra.file;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 文件 Magic Number 检测器。读取文件头部字节,校验与扩展名是否一致,防止伪装文件。
 *
 * 简化实现:覆盖常见类型(图片/文档/压缩包/音视频),文本类型(txt/csv/svg)跳过校验。
 */
public final class FileMagicNumberDetector {

    private static final int HEADER_SIZE = 16;

    /** 扩展名 -> 可接受的 magic 前缀列表(从 offset 0 开始) */
    private static final Map<String, List<byte[]>> EXT_MAGIC = new HashMap<>();

    /** 文本类扩展名,无固定 magic number,跳过校验 */
    private static final Set<String> TEXT_EXTS = Set.of("txt", "csv", "svg");

    /** RIFF 容器格式:offset 0-3 = "RIFF",offset 8-11 = 格式标识 */
    private static final Map<String, byte[]> RIFF_FORMATS = new HashMap<>();

    /** MP4 家族:offset 4-7 = "ftyp" */
    private static final Set<String> MP4_FAMILY = Set.of("mp4", "mov");

    private static final byte[] RIFF = "RIFF".getBytes();
    private static final byte[] FTYP = "ftyp".getBytes();

    static {
        // 图片
        EXT_MAGIC.put("png", List.of(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}));
        EXT_MAGIC.put("jpg", List.of(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}));
        EXT_MAGIC.put("jpeg", List.of(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}));
        EXT_MAGIC.put("gif", List.of(new byte[]{'G', 'I', 'F', '8'}));
        EXT_MAGIC.put("ico", List.of(new byte[]{0x00, 0x00, 0x01, 0x00}));

        // 文档
        EXT_MAGIC.put("pdf", List.of(new byte[]{'%', 'P', 'D', 'F'}));
        EXT_MAGIC.put("doc", List.of(ole2Magic()));
        EXT_MAGIC.put("xls", List.of(ole2Magic()));
        EXT_MAGIC.put("ppt", List.of(ole2Magic()));
        EXT_MAGIC.put("docx", List.of(zipMagic()));
        EXT_MAGIC.put("xlsx", List.of(zipMagic()));
        EXT_MAGIC.put("pptx", List.of(zipMagic()));

        // 压缩包
        EXT_MAGIC.put("zip", List.of(zipMagic()));
        EXT_MAGIC.put("rar", List.of(new byte[]{'R', 'a', 'r', '!', 0x1A, 0x07}));
        EXT_MAGIC.put("7z", List.of(new byte[]{'7', 'z', (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C}));

        // 视频
        EXT_MAGIC.put("mkv", List.of(new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3}));
        EXT_MAGIC.put("avi", List.of());  // handled by RIFF
        EXT_MAGIC.put("mp4", List.of());  // handled by MP4 family
        EXT_MAGIC.put("mov", List.of());  // handled by MP4 family

        // 音频
        EXT_MAGIC.put("mp3", List.of(new byte[]{'I', 'D', '3'}, new byte[]{(byte) 0xFF}));
        EXT_MAGIC.put("flac", List.of(new byte[]{'f', 'L', 'a', 'C'}));
        EXT_MAGIC.put("wav", List.of());  // handled by RIFF

        // WebP also uses RIFF
        RIFF_FORMATS.put("avi", "AVI ".getBytes());
        RIFF_FORMATS.put("wav", "WAVE".getBytes());
        RIFF_FORMATS.put("webp", "WEBP".getBytes());
    }

    private static byte[] ole2Magic() {
        return new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
    }

    private static byte[] zipMagic() {
        return new byte[]{0x50, 0x4B, 0x03, 0x04};
    }

    /**
     * 校验文件头与扩展名是否一致。
     *
     * @param ext    扩展名(不含点,大小写不敏感)
     * @param header 文件头字节(至少 16 字节,不足则全量传入)
     * @return true 表示一致或无法判定(文本类型),false 表示明确不一致
     */
    public static boolean isConsistent(String ext, byte[] header) {
        if (ext == null || header == null || header.length == 0) {
            return false;
        }
        String lowerExt = ext.toLowerCase();

        if (TEXT_EXTS.contains(lowerExt)) {
            return isLikelyText(header);
        }
        if (RIFF_FORMATS.containsKey(lowerExt)) {
            return isRiffFormat(header, RIFF_FORMATS.get(lowerExt));
        }
        if (MP4_FAMILY.contains(lowerExt)) {
            return isMp4Family(header);
        }
        List<byte[]> magics = EXT_MAGIC.get(lowerExt);
        if (magics == null || magics.isEmpty()) {
            // 未定义 magic 的扩展名,放宽校验
            return true;
        }
        for (byte[] magic : magics) {
            if (startsWith(header, magic)) {
                return true;
            }
        }
        return false;
    }

    public static int headerSize() {
        return HEADER_SIZE;
    }

    private static boolean isRiffFormat(byte[] header, byte[] formatTag) {
        if (header.length < 12) {
            return false;
        }
        if (!startsWith(header, RIFF)) {
            return false;
        }
        for (int i = 0; i < formatTag.length; i++) {
            if (header[8 + i] != formatTag[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isMp4Family(byte[] header) {
        if (header.length < 8) {
            return false;
        }
        for (int i = 0; i < FTYP.length; i++) {
            if (header[4 + i] != FTYP[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLikelyText(byte[] header) {
        // 文本文件头不应包含 NULL 字节
        for (byte b : header) {
            if (b == 0x00) {
                return false;
            }
        }
        return true;
    }

    private static boolean startsWith(byte[] header, byte[] magic) {
        if (header.length < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if (header[i] != magic[i]) {
                return false;
            }
        }
        return true;
    }

    private FileMagicNumberDetector() {
    }
}
