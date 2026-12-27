package xyz.zhangxiuyan.manage.book.util;

import java.math.BigDecimal;

/**
 * BigDecimal 空值安全工具。
 */
public final class Numbers {

    public static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Numbers() {
    }

    public static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
