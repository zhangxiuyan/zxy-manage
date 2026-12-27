package xyz.zhangxiuyan.manage.reader.entity.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 创建阅读书签。
 */
public record BookmarkCreateDTO(
        @NotBlank(message = "{business.reader.progress.invalid}")
        String locationType,

        @NotNull(message = "{business.reader.bookmark.location.required}")
        JsonNode location,

        @Size(max = 500, message = "{business.reader.bookmark.note.size}")
        String note
) {
}
