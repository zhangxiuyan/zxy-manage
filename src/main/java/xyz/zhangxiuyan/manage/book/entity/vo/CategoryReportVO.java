package xyz.zhangxiuyan.manage.book.entity.vo;

import java.math.BigDecimal;

public record CategoryReportVO(
        String categoryId,
        String categoryName,
        BigDecimal amount,
        BigDecimal percent
) {
}
