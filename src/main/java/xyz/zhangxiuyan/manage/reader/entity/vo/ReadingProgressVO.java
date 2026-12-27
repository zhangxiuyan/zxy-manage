package xyz.zhangxiuyan.manage.reader.entity.vo;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;

/**
 * 阅读进度。location 为格式特定 JSON。
 */
public record ReadingProgressVO(
        String locationType,
        JsonNode location,
        Double percentage,
        Integer version,
        LocalDateTime updatedAt
) {
}
