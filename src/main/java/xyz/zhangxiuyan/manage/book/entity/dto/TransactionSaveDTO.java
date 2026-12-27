package xyz.zhangxiuyan.manage.book.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record TransactionSaveDTO(
        @NotBlank
        String type,

        Long accountId,

        Long targetAccountId,

        Long categoryId,

        @NotNull
        BigDecimal amount,

        @NotNull(message = "{business.transaction.date.required}")
        LocalDate transactionDate,

        @Size(max = 500)
        String note,

        List<Long> tagIds
) {
}
