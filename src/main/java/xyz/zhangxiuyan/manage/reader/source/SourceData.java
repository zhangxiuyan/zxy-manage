package xyz.zhangxiuyan.manage.reader.source;

/**
 * 书源引擎解析出的中间数据。
 */
public final class SourceData {

    public record SearchItem(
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

    public record BookDetail(
            String name,
            String author,
            String kind,
            String wordCount,
            String intro,
            String coverUrl,
            String tocUrl,
            String lastChapter
    ) {
    }

    public record TocItem(String title, String url) {
    }

    private SourceData() {
    }
}
