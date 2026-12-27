package xyz.zhangxiuyan.manage.entity.dto;

/**
 * 文件列表查询参数。
 */
public record FileQueryDTO(
        String businessType,
        Long businessId,
        Long uploadUserId,
        Integer page,
        Integer size
) {
    public int effectivePage() {
        return page == null || page < 1 ? 1 : page;
    }

    public int effectiveSize() {
        if (size == null || size < 1) {
            return 20;
        }
        return Math.min(size, 100);
    }
}
