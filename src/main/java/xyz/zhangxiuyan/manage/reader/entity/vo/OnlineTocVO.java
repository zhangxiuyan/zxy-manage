package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.util.List;

public record OnlineTocVO(
        String mappingId,
        String sourceId,
        String sourceName,
        String sourceBookUrl,
        String bookName,
        String author,
        List<OnlineChapterVO> chapters
) {
}
