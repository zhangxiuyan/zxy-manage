package xyz.zhangxiuyan.manage.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("sys_bookmark")
public class SysBookmark implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;

    private String title;

    private String url;

    private String icon;

    private String description;

    private Short type;

    private Long parentId;

    private Integer sort;

    private Short deleteMark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
