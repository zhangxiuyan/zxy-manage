package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 将搜索结果加入书架，创建 OnlineBook + SourceBookMapping。
 */
public record OnlineBookCreateDTO(
        @NotNull(message = "{business.reader.online.book.invalid}")
        Long sourceId,

        @NotBlank(message = "{business.reader.online.book.invalid}")
        @Size(max = 255)
        String bookName,

        @Size(max = 200)
        String author,

        @Size(max = 255)
        String kind,

        @Size(max = 64)
        String wordCount,

        @Size(max = 255)
        String lastChapter,

        String intro,

        @Size(max = 1024)
        String coverUrl,

        @NotBlank(message = "{business.reader.online.book.invalid}")
        @Size(max = 1024)
        String bookUrl
) {
}
