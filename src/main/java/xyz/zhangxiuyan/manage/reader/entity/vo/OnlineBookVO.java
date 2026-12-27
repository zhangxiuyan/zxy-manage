package xyz.zhangxiuyan.manage.reader.entity.vo;

public record OnlineBookVO(
        String bookId,
        String onlineBookId,
        String title,
        String author,
        String kind,
        String wordCount,
        String intro,
        String lastChapter,
        String coverUrl,
        String sourceId,
        String sourceName,
        String mappingId,
        String sourceBookUrl
) {
}
