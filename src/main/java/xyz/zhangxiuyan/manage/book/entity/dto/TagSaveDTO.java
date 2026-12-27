package xyz.zhangxiuyan.manage.book.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TagSaveDTO(
        @NotBlank
        @Size(max = 64)
        String name,

        @Size(max = 16)
        String color
) {
}
