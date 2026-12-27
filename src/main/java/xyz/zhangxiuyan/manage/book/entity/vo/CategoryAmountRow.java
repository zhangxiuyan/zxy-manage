package xyz.zhangxiuyan.manage.book.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 分类金额聚合行（MyBatis 行映射）。
 */
@Data
public class CategoryAmountRow {

    private Long categoryId;

    private BigDecimal amount;
}
