package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.util.List;

public record ChangeSourceMatchVO(
        String mappingId,
        String sourceId,
        String sourceName,
        String confidence,
        boolean applied,
        String matchedChapterId,
        List<ChapterCandidateVO> candidates
) {
}
