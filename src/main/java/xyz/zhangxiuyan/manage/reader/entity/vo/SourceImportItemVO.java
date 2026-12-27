package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.util.List;

public record SourceImportItemVO(
        int index,
        String name,
        String bookSourceUrl,
        String action,
        List<String> warnings,
        String error
) {
}
