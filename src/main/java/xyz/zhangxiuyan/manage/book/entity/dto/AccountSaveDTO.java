package xyz.zhangxiuyan.manage.book.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AccountSaveDTO(
        @NotBlank
        @Size(max = 64)
        String name,

        @NotBlank
        @Size(max = 16)
        String type,

        BigDecimal initialBalance,

        @Size(max = 64)
        String icon,

        Integer sort,

        Integer enabled
) {
}
