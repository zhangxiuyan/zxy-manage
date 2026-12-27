package xyz.zhangxiuyan.manage.book.entity.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AccountVO(
        String id,
        String name,
        String type,
        BigDecimal initialBalance,
        BigDecimal balance,
        String icon,
        Integer sort,
        Integer enabled,
        LocalDateTime createTime
) {
}
