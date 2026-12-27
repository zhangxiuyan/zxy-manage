package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.time.LocalDateTime;
import java.util.List;

public record SourceVO(
        String id,
        String name,
        String bookSourceUrl,
        String groupName,
        int priority,
        int enabled,
        String sourceVersion,
        String rawJson,
        List<String> warnings,
        LocalDateTime createTime,
        LocalDateTime updateTime
) {
}
