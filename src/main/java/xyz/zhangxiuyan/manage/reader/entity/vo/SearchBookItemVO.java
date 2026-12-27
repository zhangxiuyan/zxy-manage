package xyz.zhangxiuyan.manage.reader.entity.vo;

public record SearchBookItemVO(
        String sourceId,
        String sourceName,
        String bookName,
        String author,
        String kind,
        String wordCount,
        String lastChapter,
        String intro,
        String coverUrl,
        String bookUrl
) {
}
