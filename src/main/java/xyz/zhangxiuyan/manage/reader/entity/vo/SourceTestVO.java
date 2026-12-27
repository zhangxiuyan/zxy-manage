package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.util.List;

public record SourceTestVO(
        boolean success,
        String operation,
        long durationMs,
        Integer httpStatus,
        Object result,
        List<String> diagnostics,
        String error,
        Integer code
) {
}
