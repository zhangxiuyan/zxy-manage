package xyz.zhangxiuyan.manage.book.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record BudgetSaveDTO(
        @NotNull
        Long categoryId,

        @NotBlank
        String month,

        @NotNull
        BigDecimal amount
) {
}
