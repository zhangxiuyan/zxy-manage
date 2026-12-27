package xyz.zhangxiuyan.manage.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 文件下载审计日志。冗余 file_name/file_md5,防文件被删后审计丢失上下文。
 */
@Data
@NoArgsConstructor
@TableName("sys_file_download_log")
public class SysFileDownloadLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("file_id")
    private Long fileId;

    @TableField("file_name")
    private String fileName;

    @TableField("file_md5")
    private String fileMd5;

    @TableField("download_user_id")
    private Long downloadUserId;

    @TableField("download_ip")
    private String downloadIp;

    @TableField("user_agent")
    private String userAgent;

    @TableField("deleted")
    private Integer deleted;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
