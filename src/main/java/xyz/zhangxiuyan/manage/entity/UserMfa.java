package xyz.zhangxiuyan.manage.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户MFA配置实体
 *
 * @author zxy
 * @version 1.0 - 2025/10/23
 */
@Data
@TableName("user_mfa")
public class UserMfa {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 用户ID
     */
    @TableField("user_id")
    private Long userId;

    /**
     * MFA类型: TOTP, SMS, EMAIL
     */
    @TableField("mfa_type")
    private String mfaType;

    /**
     * 加密存储的密钥
     */
    @TableField("secret_key")
    private String secretKey;

    /**
     * 加密存储的备份码 (JSON array)
     */
    @TableField("backup_codes")
    private String backupCodes;

    /**
     * 是否启用
     */
    @TableField("enabled")
    private Boolean enabled;

    /**
     * 创建时间
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
