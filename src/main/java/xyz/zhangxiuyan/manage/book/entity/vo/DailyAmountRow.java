package xyz.zhangxiuyan.manage.book.entity.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 按日收支聚合行（MyBatis 行映射）。
 */
@Data
public class DailyAmountRow {

    private LocalDate date;

    private BigDecimal income;

    private BigDecimal expense;
}
