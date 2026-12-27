package xyz.zhangxiuyan.manage.reader.entity.vo;

public record ChapterCandidateVO(
        String chapterId,
        String title,
        int index,
        String url,
        double score,
        double titleScore,
        double orderScore,
        double fingerprintScore,
        String reason
) {
}
