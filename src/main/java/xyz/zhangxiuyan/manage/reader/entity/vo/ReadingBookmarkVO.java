package xyz.zhangxiuyan.manage.reader.entity.vo;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;

/**
 * 阅读书签。
 */
public record ReadingBookmarkVO(
        String id,
        String bookId,
        String locationType,
        JsonNode location,
        String note,
        LocalDateTime createTime
) {
}
