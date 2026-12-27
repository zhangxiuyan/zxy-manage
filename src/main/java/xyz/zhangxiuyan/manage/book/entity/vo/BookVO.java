package xyz.zhangxiuyan.manage.book.entity.vo;

import java.time.LocalDateTime;

public record BookVO(
        String id,
        String name,
        String ownerId,
        String remark,
        String role,
        LocalDateTime createTime
) {
}
