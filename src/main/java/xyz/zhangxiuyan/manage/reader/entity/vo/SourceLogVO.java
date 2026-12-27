package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.time.LocalDateTime;

public record SourceLogVO(
        String id,
        String sourceId,
        String operation,
        long durationMs,
        Integer httpStatus,
        String errorMessage,
        boolean policyBlocked,
        LocalDateTime createdAt
) {
}
