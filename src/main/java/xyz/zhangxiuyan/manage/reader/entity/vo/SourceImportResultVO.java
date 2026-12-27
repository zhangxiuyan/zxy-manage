package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.util.List;

public record SourceImportResultVO(
        int created,
        int skipped,
        int overwritten,
        int failed,
        List<SourceImportItemVO> items
) {
}
