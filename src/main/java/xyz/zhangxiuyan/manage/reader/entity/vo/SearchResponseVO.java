package xyz.zhangxiuyan.manage.reader.entity.vo;

import java.util.List;

public record SearchResponseVO(
        List<SearchSourceGroupVO> groups,
        boolean truncated
) {
}
