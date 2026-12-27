package xyz.zhangxiuyan.manage.reader.entity.vo;

public record ChapterContentVO(
        String chapterId,
        String title,
        String chapterUrl,
        int chapterIndex,
        String prevChapterId,
        String nextChapterId,
        String contentHtml,
        boolean fromCache
) {
}
