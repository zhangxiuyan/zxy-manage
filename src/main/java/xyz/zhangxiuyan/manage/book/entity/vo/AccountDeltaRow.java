package xyz.zhangxiuyan.manage.book.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 账户收支净额聚合行（MyBatis 行映射）。
 */
@Data
public class AccountDeltaRow {

    private Long accountId;

    private BigDecimal income;

    private BigDecimal expense;

    private BigDecimal transferOut;
}
