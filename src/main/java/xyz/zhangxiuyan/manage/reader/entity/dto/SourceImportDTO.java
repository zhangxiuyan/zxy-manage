package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 书源导入请求。strategy: skip（默认）/ overwrite。
 */
public record SourceImportDTO(
        @NotBlank(message = "{business.reader.source.import.invalid}")
        String json,
        String strategy
) {
    public boolean overwrite() {
        return "overwrite".equalsIgnoreCase(strategy);
    }
}
