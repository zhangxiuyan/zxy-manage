package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.util.Map;

public record SourceMetricsVO(
        long total,
        long failed,
        long blocked,
        Map<String, Long> byOperation
) {
}
