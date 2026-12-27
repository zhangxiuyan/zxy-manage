package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * 批量导出书源（仅能导出自己的书源）。
 */
public record SourceExportDTO(
        @NotEmpty(message = "{business.reader.source.test.invalid}")
        List<Long> ids
) {
}
