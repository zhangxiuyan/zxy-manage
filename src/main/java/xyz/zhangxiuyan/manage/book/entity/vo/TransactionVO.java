package xyz.zhangxiuyan.manage.book.entity.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record TransactionVO(
        String id,
        String type,
        String accountId,
        String accountName,
        String targetAccountId,
        String targetAccountName,
        String categoryId,
        String categoryName,
        BigDecimal amount,
        LocalDate transactionDate,
        String note,
        List<TagVO> tags,
        LocalDateTime createTime
) {
}
