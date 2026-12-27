package xyz.zhangxiuyan.manage.reader.entity.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 书源测试控制台请求。operation: search / detail / toc / content。
 */
public record SourceTestDTO(
        @NotBlank(message = "{business.reader.source.test.invalid}")
        String operation,
        String keyword,
        String bookUrl,
        String chapterUrl
) {
}
