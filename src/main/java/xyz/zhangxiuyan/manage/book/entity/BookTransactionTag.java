package xyz.zhangxiuyan.manage.book.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 流水-标签关联。更新流水时物理删插，不软删。
 */
@Data
@TableName("book_transaction_tag")
public class BookTransactionTag implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long transactionId;

    private Long tagId;
}
