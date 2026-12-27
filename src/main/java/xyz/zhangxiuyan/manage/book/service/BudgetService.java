package xyz.zhangxiuyan.manage.book.service;

import xyz.zhangxiuyan.manage.book.entity.dto.BudgetSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.BudgetVO;

import java.util.List;

public interface BudgetService {

    List<BudgetVO> list(Long bookId, String month, Long userId);

    /**
     * 按（账本, 分类, 月份）新增或更新预算。
     */
    void upsert(Long bookId, BudgetSaveDTO dto, Long userId);

    void delete(Long bookId, Long budgetId, Long userId);
}
