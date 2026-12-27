package xyz.zhangxiuyan.manage.book.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import xyz.zhangxiuyan.manage.book.entity.dto.TransactionQueryDTO;
import xyz.zhangxiuyan.manage.book.entity.dto.TransactionSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.TransactionVO;

public interface TransactionService {

    IPage<TransactionVO> page(Long bookId, TransactionQueryDTO query, Long userId);

    TransactionVO get(Long bookId, Long transactionId, Long userId);

    void create(Long bookId, TransactionSaveDTO dto, Long userId);

    void update(Long bookId, Long transactionId, TransactionSaveDTO dto, Long userId);

    void delete(Long bookId, Long transactionId, Long userId);

    /**
     * 按与列表相同的筛选条件导出 CSV（UTF-8 带 BOM）。
     */
    byte[] exportCsv(Long bookId, TransactionQueryDTO query, Long userId);
}
