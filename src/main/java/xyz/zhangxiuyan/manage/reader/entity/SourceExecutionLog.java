package xyz.zhangxiuyan.manage.reader.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 书源执行诊断日志（脱敏，按 owner 隔离，保留 7 天后清理）。
 */
@Data
@TableName("reader_source_log")
public class SourceExecutionLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long ownerId;

    private Long sourceId;

    private String operation;

    private Long durationMs;

    private Integer httpStatus;

    private String errorMessage;

    private Integer policyBlocked;

    private LocalDateTime createdAt;
}
