package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 编辑书籍元数据。
 */
public record LibraryBookUpdateDTO(
        @NotBlank(message = "{business.reader.book.title.required}")
        @Size(max = 200, message = "{business.reader.book.title.size}")
        String title,

        @Size(max = 200, message = "{business.reader.book.author.size}")
        String author
) {
}
