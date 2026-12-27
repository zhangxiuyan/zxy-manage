package xyz.zhangxiuyan.manage.reader.entity.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 保存阅读进度。version 为客户端持有的当前进度版本（首次保存为 0 或空）。
 */
public record ProgressSaveDTO(
        @NotBlank(message = "{business.reader.progress.invalid}")
        String locationType,

        @NotNull(message = "{business.reader.progress.invalid}")
        JsonNode location,

        Double percentage,

        Integer version
) {
}
