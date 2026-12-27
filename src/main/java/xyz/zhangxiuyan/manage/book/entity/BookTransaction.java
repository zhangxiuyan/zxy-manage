package xyz.zhangxiuyan.manage.book.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 收支流水。
 * <ul>
 *     <li>income / expense：accountId 必填、categoryId 必填、targetAccountId 为空</li>
 *     <li>transfer：accountId（转出）与 targetAccountId（转入）必填且不同、categoryId 为空</li>
 * </ul>
 * amount 恒为正数，方向由 type 决定；统计一律以 transactionDate 为准。
 */
@Data
@TableName("book_transaction")
public class BookTransaction implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long bookId;

    private String type;

    private Long accountId;

    private Long targetAccountId;

    private Long categoryId;

    private BigDecimal amount;

    private LocalDate transactionDate;

    private String note;

    private Integer deleted;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
