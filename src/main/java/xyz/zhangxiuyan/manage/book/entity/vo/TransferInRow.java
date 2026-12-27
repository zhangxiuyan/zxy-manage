package xyz.zhangxiuyan.manage.book.entity.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 账户累计转入聚合行（MyBatis 行映射）。
 */
@Data
public class TransferInRow {

    private Long accountId;

    private BigDecimal amount;
}
