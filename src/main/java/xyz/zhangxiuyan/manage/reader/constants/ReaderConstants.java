package xyz.zhangxiuyan.manage.reader.constants;

import java.util.Set;

/**
 * 阅读模块常量：格式、资产类型、逻辑删除与默认分页。
 */
public final class ReaderConstants {

    public static final int NOT_DELETED = 0;
    public static final int DELETED = 1;

    public static final String FORMAT_EPUB = "epub";
    public static final String FORMAT_PDF = "pdf";
    public static final String FORMAT_TXT = "txt";
    public static final String FORMAT_DOCX = "docx";
    public static final String FORMAT_MARKDOWN = "markdown";
    public static final String FORMAT_ONLINE = "online";

    public static final String ASSET_ORIGINAL = "original";
    public static final String ASSET_COVER = "cover";
    public static final String ASSET_DERIVED = "derived";

    public static final Set<String> LOCATION_TYPES = Set.of(
            FORMAT_EPUB, FORMAT_PDF, FORMAT_TXT, FORMAT_DOCX, FORMAT_MARKDOWN, FORMAT_ONLINE);

    public static final String STORAGE_KEY_PREFIX = "/reader";

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    /** 进度/书签位置 JSON 最大长度（字符） */
    public static final int MAX_LOCATION_JSON_LENGTH = 16 * 1024;

    private ReaderConstants() {
    }
}
