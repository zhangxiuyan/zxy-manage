package xyz.zhangxiuyan.manage.book.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookCreateDTO(
        @NotBlank(message = "{business.book.name.required}")
        @Size(max = 64, message = "{business.book.name.size}")
        String name,

        @Size(max = 255)
        String remark
) {
}
