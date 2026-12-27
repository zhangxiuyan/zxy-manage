package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 创建单个书源（原始 Legado JSON 对象）。
 */
public record SourceCreateDTO(
        @NotBlank(message = "{business.reader.source.import.invalid}")
        String rawJson
) {
}
