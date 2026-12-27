package xyz.zhangxiuyan.manage.entity.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

@Data
@EqualsAndHashCode(callSuper = true)
public class SysBookmarkDTO extends CommonDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long parentId;

    private Short type;
}
