package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.Size;

/**
 * 更新书源：rawJson 非空时重新解析元数据并刷新 sourceVersion；显式字段可覆盖。
 */
public record SourceUpdateDTO(
        String rawJson,
        @Size(max = 200, message = "{business.reader.source.name.required}")
        String name,
        @Size(max = 128)
        String groupName,
        Integer priority,
        Integer enabled
) {
}
