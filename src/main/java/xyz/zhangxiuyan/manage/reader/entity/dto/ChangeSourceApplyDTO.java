package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 低置信度换源确认：切换到指定映射并跳转到用户选择的章节（chapterId 可空表示从第一章开始）。
 */
public record ChangeSourceApplyDTO(
        @NotNull(message = "{business.reader.online.book.invalid}")
        Long mappingId,
        Long chapterId
) {
}
