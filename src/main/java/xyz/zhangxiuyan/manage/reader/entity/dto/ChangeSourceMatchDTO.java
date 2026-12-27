package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 换源匹配：用户选定目标书源与搜索结果，服务端建/复用映射、拉取目录并计算章节匹配。
 */
public record ChangeSourceMatchDTO(
        @NotNull(message = "{business.reader.online.book.invalid}")
        Long sourceId,

        @NotBlank(message = "{business.reader.online.book.invalid}")
        String bookUrl,

        String bookName,

        String author,

        /** 当前阅读章节 ID（用于提取标题/序号/正文指纹） */
        Long currentChapterId
) {
}
