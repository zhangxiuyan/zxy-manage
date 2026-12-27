package xyz.zhangxiuyan.manage.reader.exception;

import xyz.zhangxiuyan.manage.exception.ErrorCode;

/**
 * 阅读模块错误码。
 * <p>code 为稳定的数字机器码（按模块分段：501xx 书籍、502xx 资产、503xx 书源、
 * 504xx 在线书/映射、505xx 搜索/章节/出站安全、506xx 进度、507xx 书签），
 * message 为 i18n 消息 key（由 GlobalExceptionHandler 本地化）。</p>
 */
public enum ReaderErrorCode implements ErrorCode {

    BOOK_NOT_FOUND(50101, "business.reader.book.not.found"),
    BOOK_FILE_REQUIRED(50102, "business.reader.book.file.required"),
    BOOK_FORMAT_UNSUPPORTED(50103, "business.reader.book.format.unsupported"),
    BOOK_FILE_SIGNATURE_INVALID(50104, "business.reader.book.file.signature.invalid"),
    BOOK_FILE_TOO_LARGE(50105, "business.reader.book.file.too.large"),
    BOOK_ARCHIVE_UNSAFE(50106, "business.reader.book.archive.unsafe"),
    BOOK_EPUB_INVALID(50107, "business.reader.book.epub.invalid"),
    BOOK_UPLOAD_FAILED(50108, "business.reader.book.upload.failed"),
    BOOK_DELETE_STORAGE_FAILED(50109, "business.reader.book.delete.storage.failed"),

    ASSET_NOT_FOUND(50201, "business.reader.asset.not.found"),
    ASSET_STORAGE_ERROR(50202, "business.reader.asset.storage.error"),

    SOURCE_NOT_FOUND(50301, "business.reader.source.not.found"),
    SOURCE_DISABLED(50302, "business.reader.source.disabled"),
    SOURCE_NAME_REQUIRED(50303, "business.reader.source.name.required"),
    SOURCE_URL_REQUIRED(50304, "business.reader.source.url.required"),
    SOURCE_LIMIT_EXCEEDED(50305, "business.reader.source.limit.exceeded"),
    SOURCE_IN_USE(50306, "business.reader.source.in.use"),
    SOURCE_IMPORT_INVALID(50307, "business.reader.source.import.invalid"),
    SOURCE_IMPORT_TOO_LARGE(50308, "business.reader.source.import.too.large"),
    SOURCE_URL_EXISTS(50309, "business.reader.source.url.exists"),
    SOURCE_TEST_INVALID(50310, "business.reader.source.test.invalid"),
    SOURCE_ADMIN_REQUIRED(50311, "business.reader.source.admin.required"),

    ONLINE_BOOK_NOT_FOUND(50401, "business.reader.online.book.not.found"),
    ONLINE_MAPPING_NOT_FOUND(50402, "business.reader.online.mapping.not.found"),
    ONLINE_BOOK_INVALID(50403, "business.reader.online.book.invalid"),

    SEARCH_KEYWORD_REQUIRED(50501, "business.reader.search.keyword.required"),
    RULE_UNSUPPORTED(50502, "business.reader.rule.unsupported"),
    SOURCE_REQUEST_BLOCKED(50503, "business.reader.request.blocked"),
    SOURCE_REQUEST_FAILED(50504, "business.reader.request.failed"),
    SOURCE_REQUEST_TIMEOUT(50505, "business.reader.request.timeout"),
    SOURCE_QUOTA_EXCEEDED(50506, "business.reader.request.quota.exceeded"),
    SOURCE_BUSY(50507, "business.reader.request.busy"),
    CHAPTER_NOT_FOUND(50508, "business.reader.chapter.not.found"),
    CHAPTER_FETCH_FAILED(50509, "business.reader.chapter.fetch.failed"),
    IMAGE_PROXY_FAILED(50510, "business.reader.image.proxy.failed"),
    IMAGE_PROXY_BLOCKED(50511, "business.reader.image.proxy.blocked"),
    SOURCE_RESPONSE_TOO_LARGE(50512, "business.reader.request.response.too.large"),

    PROGRESS_INVALID(50601, "business.reader.progress.invalid"),
    PROGRESS_LOCATION_TOO_LARGE(50602, "business.reader.progress.location.too.large"),

    BOOKMARK_NOT_FOUND(50701, "business.reader.bookmark.not.found");

    private final int code;
    private final String messageKey;

    ReaderErrorCode(int code, String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return messageKey;
    }
}
