package xyz.zhangxiuyan.manage.book.entity.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record MonthlyReportVO(
        String month,
        BigDecimal income,
        BigDecimal expense,
        BigDecimal balance,
        List<DayAmount> days
) {
    public record DayAmount(LocalDate date, BigDecimal income, BigDecimal expense) {
    }
}
