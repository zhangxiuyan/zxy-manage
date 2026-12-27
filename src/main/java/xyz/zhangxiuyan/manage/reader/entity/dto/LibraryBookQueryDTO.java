package xyz.zhangxiuyan.manage.reader.entity.dto;

import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;

/**
 * 书架分页查询参数。
 */
public record LibraryBookQueryDTO(
        String keyword,
        Integer pageNum,
        Integer pageSize
) {
    public long effectivePage() {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public long effectiveSize() {
        if (pageSize == null || pageSize < 1) {
            return ReaderConstants.DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, ReaderConstants.MAX_PAGE_SIZE);
    }
}
