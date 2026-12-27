package xyz.zhangxiuyan.manage.reader.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 在线书到某个书源结果的映射（保留历史映射以支持切回）。
 */
@Data
@TableName("reader_source_mapping")
public class SourceBookMapping implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long ownerId;

    private Long onlineBookId;

    private Long sourceId;

    private String sourceBookUrl;

    private String bookName;

    private String author;

    private String coverUrl;

    /** 1 当前使用的映射，0 历史映射 */
    private Integer selected;

    private Integer deleted;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
