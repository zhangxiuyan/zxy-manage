package xyz.zhangxiuyan.manage.book.entity.dto;

import java.time.LocalDate;

/**
 * 流水查询参数。month 优先；否则使用 startDate/endDate（endDate 含当日）。
 */
public record TransactionQueryDTO(
        String month,
        LocalDate startDate,
        LocalDate endDate,
        String type,
        Long accountId,
        Long categoryId,
        Long tagId,
        String keyword,
        Integer pageNum,
        Integer pageSize
) {
    public long effectivePage() {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public long effectiveSize() {
        if (pageSize == null || pageSize < 1) {
            return 20;
        }
        return Math.min(pageSize, 100);
    }
}
