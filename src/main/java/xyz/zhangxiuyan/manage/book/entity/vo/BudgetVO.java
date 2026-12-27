package xyz.zhangxiuyan.manage.book.entity.vo;

import java.math.BigDecimal;

public record BudgetVO(
        String id,
        String categoryId,
        String categoryName,
        String month,
        BigDecimal amount,
        BigDecimal used,
        BigDecimal percent
) {
}
