package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.time.LocalDateTime;

/**
 * 书架书籍元数据。ID 以字符串返回，避免 JS 大数精度丢失。
 */
public record LibraryBookVO(
        String id,
        String format,
        String title,
        String author,
        Long fileSize,
        boolean hasCover,
        Double percentage,
        LocalDateTime lastReadAt,
        LocalDateTime createTime,
        LocalDateTime updateTime
) {
}
