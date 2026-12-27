package xyz.zhangxiuyan.manage.book.entity.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class CategoryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String name;

    private String type;

    private String parentId;

    private String icon;

    private Integer sort;

    private Integer enabled;

    private List<CategoryVO> children;
}
