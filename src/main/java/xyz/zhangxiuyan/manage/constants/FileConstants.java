package xyz.zhangxiuyan.manage.constants;

import java.util.Set;

/**
 * 文件模块常量:扩展名白名单、大小上限、状态码。
 */
public final class FileConstants {

    /** 最大文件大小 200MB */
    public static final long MAX_FILE_SIZE = 200L * 1024 * 1024;

    /** 允许的扩展名白名单(小写,不含点) */
    public static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            // 图片
            "png", "jpg", "jpeg", "gif", "svg", "webp", "ico",
            // 文档
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv",
            // 压缩包
            "zip", "rar", "7z",
            // 视频
            "mp4", "mov", "avi", "mkv",
            // 音频
            "mp3", "wav", "flac"
    );

    /** businessType 允许字符:[a-zA-Z0-9_-] */
    public static final String BUSINESS_TYPE_PATTERN = "^[a-zA-Z0-9_-]{1,50}$";

    /** 文件状态:0=pending(待绑定业务) */
    public static final int STATUS_PENDING = 0;

    /** 文件状态:1=bound(已绑定业务) */
    public static final int STATUS_BOUND = 1;

    private FileConstants() {
    }
}
