package xyz.zhangxiuyan.manage.book.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.book.entity.BookCategory;
import xyz.zhangxiuyan.manage.book.entity.BookMember;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryAmountRow;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.CompareReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.DailyAmountRow;
import xyz.zhangxiuyan.manage.book.entity.vo.MonthlyReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.SummaryRow;
import xyz.zhangxiuyan.manage.book.mapper.BookCategoryMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookReportMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    @Mock
    private BookMemberService bookMemberService;

    @Mock
    private BookReportMapper reportMapper;

    @Mock
    private BookCategoryMapper categoryMapper;

    @InjectMocks
    private ReportServiceImpl service;

    @BeforeEach
    void setUp() {
        when(bookMemberService.requireMember(1L, 9L)).thenReturn(new BookMember());
    }

    private static SummaryRow summary(String income, String expense) {
        SummaryRow row = new SummaryRow();
        row.setIncome(new BigDecimal(income));
        row.setExpense(new BigDecimal(expense));
        return row;
    }

    @Test
    @DisplayName("月度报表补齐当月每一天，缺失日期补 0")
    void monthly_fillsAllDaysOfMonth() {
        when(reportMapper.selectSummary(any(), any(), any())).thenReturn(summary("100.00", "40.00"));
        DailyAmountRow day1 = new DailyAmountRow();
        day1.setDate(LocalDate.of(2026, 12, 1));
        day1.setIncome(new BigDecimal("100.00"));
        day1.setExpense(BigDecimal.ZERO);
        when(reportMapper.selectDailyAmounts(any(), any(), any())).thenReturn(List.of(day1));

        MonthlyReportVO report = service.monthly(1L, "2026-12", 9L);

        assertThat(report.days()).hasSize(31);
        assertThat(report.days().get(0).income()).isEqualByComparingTo("100.00");
        assertThat(report.days().get(1).income()).isEqualByComparingTo("0.00");
        assertThat(report.balance()).isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("2 月同日对比按当月天数截断，ratio 为百分比")
    void compare_dayBeyondMonthLength_clampsToLastDay() {
        when(reportMapper.selectDayAmount(1L, LocalDate.of(2026, 2, 28)))
                .thenReturn(summary("50.00", "30.00"));
        when(reportMapper.selectDayAmount(1L, LocalDate.of(2026, 1, 31)))
                .thenReturn(summary("100.00", "60.00"));

        CompareReportVO report = service.compare(1L, "2026-02", 31, 9L);

        assertThat(report.date()).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(report.prevDate()).isEqualTo(LocalDate.of(2026, 1, 31));
        assertThat(report.incomeRatio()).isEqualByComparingTo("50.0");
        assertThat(report.expenseRatio()).isEqualByComparingTo("50.0");
    }

    @Test
    @DisplayName("上月为 0 时比例返回 null")
    void compare_previousZero_ratioNull() {
        when(reportMapper.selectDayAmount(1L, LocalDate.of(2026, 12, 5)))
                .thenReturn(summary("80.00", "20.00"));
        when(reportMapper.selectDayAmount(1L, LocalDate.of(2026, 11, 5)))
                .thenReturn(summary("0.00", "0.00"));

        CompareReportVO report = service.compare(1L, "2026-12", 5, 9L);

        assertThat(report.incomeRatio()).isNull();
        assertThat(report.expenseRatio()).isNull();
    }

    @Test
    @DisplayName("分类占比汇总到一级分类并按金额降序")
    void category_rollsUpChildrenToParent() {
        BookCategory root = new BookCategory();
        root.setId(1L);
        root.setName("餐饮");
        root.setParentId(0L);
        BookCategory child = new BookCategory();
        child.setId(2L);
        child.setName("外卖");
        child.setParentId(1L);
        BookCategory other = new BookCategory();
        other.setId(3L);
        other.setName("交通");
        other.setParentId(0L);
        when(categoryMapper.selectList(any())).thenReturn(List.of(root, child, other));

        CategoryAmountRow childRow = new CategoryAmountRow();
        childRow.setCategoryId(2L);
        childRow.setAmount(new BigDecimal("60.00"));
        CategoryAmountRow otherRow = new CategoryAmountRow();
        otherRow.setCategoryId(3L);
        otherRow.setAmount(new BigDecimal("40.00"));
        when(reportMapper.selectCategoryAmounts(any(), any(), any(), any()))
                .thenReturn(List.of(childRow, otherRow));

        List<CategoryReportVO> result = service.category(1L, "2026-12", "expense", 9L);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).categoryName()).isEqualTo("餐饮");
        assertThat(result.get(0).amount()).isEqualByComparingTo("60.00");
        assertThat(result.get(0).percent()).isEqualByComparingTo("60.0");
        assertThat(result.get(1).categoryName()).isEqualTo("交通");
    }
}
