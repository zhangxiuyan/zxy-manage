package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.util.List;

public record SearchSourceGroupVO(
        String sourceId,
        String sourceName,
        String status,
        long durationMs,
        String error,
        boolean truncated,
        List<SearchBookItemVO> items
) {
}
