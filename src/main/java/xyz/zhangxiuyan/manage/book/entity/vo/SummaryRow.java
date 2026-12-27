package xyz.zhangxiuyan.manage.book.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 区间收入/支出汇总行（MyBatis 行映射）。
 */
@Data
public class SummaryRow {

    private BigDecimal income;

    private BigDecimal expense;
}
