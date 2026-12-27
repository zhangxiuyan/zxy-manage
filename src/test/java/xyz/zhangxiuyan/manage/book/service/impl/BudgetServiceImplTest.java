package xyz.zhangxiuyan.manage.book.service.impl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.book.entity.BookCategory;
import xyz.zhangxiuyan.manage.book.entity.BookMember;
import xyz.zhangxiuyan.manage.book.entity.dto.BudgetSaveDTO;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookBudgetMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookCategoryMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookReportMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BudgetServiceImplTest {

    @Mock
    private BookBudgetMapper budgetMapper;

    @Mock
    private BookCategoryMapper categoryMapper;

    @Mock
    private BookReportMapper reportMapper;

    @Mock
    private BookMemberService bookMemberService;

    @InjectMocks
    private BudgetServiceImpl service;

    @Test
    @DisplayName("父分类已用金额包含子分类支出")
    void usageOf_parentIncludesChildren() {
        Map<Long, BookCategory> categories = new HashMap<>();
        BookCategory root = new BookCategory();
        root.setId(1L);
        root.setParentId(0L);
        categories.put(1L, root);
        BookCategory child = new BookCategory();
        child.setId(2L);
        child.setParentId(1L);
        categories.put(2L, child);

        Map<Long, BigDecimal> expense = new HashMap<>();
        expense.put(1L, new BigDecimal("100.00"));
        expense.put(2L, new BigDecimal("50.00"));
        expense.put(3L, new BigDecimal("20.00"));

        assertThat(BudgetServiceImpl.usageOf(1L, categories, expense)).isEqualByComparingTo("150.00");
        assertThat(BudgetServiceImpl.usageOf(2L, categories, expense)).isEqualByComparingTo("50.00");
        assertThat(BudgetServiceImpl.usageOf(3L, categories, expense)).isEqualByComparingTo("20.00");
    }

    @Test
    @DisplayName("预算金额必须大于 0")
    void upsert_nonPositiveAmount_throws() {
        when(bookMemberService.requireMember(1L, 9L)).thenReturn(new BookMember());
        BudgetSaveDTO dto = new BudgetSaveDTO(21L, "2026-12", BigDecimal.ZERO);

        assertThatThrownBy(() -> service.upsert(1L, dto, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.BUDGET_AMOUNT_INVALID.getCode()));
    }

    @Test
    @DisplayName("预算只能绑定支出分类")
    void upsert_incomeCategory_throwsExpenseOnly() {
        when(bookMemberService.requireMember(1L, 9L)).thenReturn(new BookMember());
        BookCategory income = new BookCategory();
        income.setId(21L);
        income.setType("income");
        when(categoryMapper.selectOne(any())).thenReturn(income);

        BudgetSaveDTO dto = new BudgetSaveDTO(21L, "2026-12", BigDecimal.TEN);

        assertThatThrownBy(() -> service.upsert(1L, dto, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.BUDGET_CATEGORY_NOT_EXPENSE.getCode()));
    }

    @Test
    @DisplayName("月份格式非法被拒绝")
    void upsert_invalidMonth_throws() {
        when(bookMemberService.requireMember(1L, 9L)).thenReturn(new BookMember());
        BudgetSaveDTO dto = new BudgetSaveDTO(21L, "2026-13", BigDecimal.TEN);

        assertThatThrownBy(() -> service.upsert(1L, dto, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.BUDGET_MONTH_INVALID.getCode()));
    }
}
