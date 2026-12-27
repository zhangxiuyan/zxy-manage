package xyz.zhangxiuyan.manage.entity.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class SysBookmarkVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String title;

    private String url;

    private String icon;

    private String description;

    private Short type;

    private Long parentId;

    private Integer sort;

    private LocalDateTime createTime;

    private List<SysBookmarkVO> children;
}
