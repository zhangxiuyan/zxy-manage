package xyz.zhangxiuyan.manage.book.util;

import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/**
 * 月份工具，月份统一使用 YYYY-MM 格式。
 */
public final class MonthUtils {

    private MonthUtils() {
    }

    public static YearMonth parse(String month) {
        if (month == null || month.isBlank()) {
            throw new BusinessException(BookErrorCode.BUDGET_MONTH_INVALID);
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException e) {
            throw new BusinessException(BookErrorCode.BUDGET_MONTH_INVALID);
        }
    }

    /**
     * [当月第一天, 下月第一天)。
     */
    public static LocalDate startOf(YearMonth month) {
        return month.atDay(1);
    }

    public static LocalDate endExclusiveOf(YearMonth month) {
        return month.plusMonths(1).atDay(1);
    }
}
