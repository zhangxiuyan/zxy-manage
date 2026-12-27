package xyz.zhangxiuyan.manage.book.entity.vo;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 单日同期对比：本月第 D 天 vs 上月第 min(D, 上月天数) 天。
 * ratio 为 本月/上月 的百分比；上月为 0 时为 null。
 */
public record CompareReportVO(
        LocalDate date,
        LocalDate prevDate,
        BigDecimal income,
        BigDecimal expense,
        BigDecimal prevIncome,
        BigDecimal prevExpense,
        BigDecimal incomeRatio,
        BigDecimal expenseRatio
) {
}
