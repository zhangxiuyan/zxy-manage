package xyz.zhangxiuyan.manage.book.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategorySaveDTO(
        @NotBlank
        @Size(max = 64)
        String name,

        @NotBlank
        @Size(max = 16)
        String type,

        Long parentId,

        @Size(max = 64)
        String icon,

        Integer sort,

        Integer enabled
) {
}
