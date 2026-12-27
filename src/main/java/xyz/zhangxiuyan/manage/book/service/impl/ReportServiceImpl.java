package xyz.zhangxiuyan.manage.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.book.constants.BookConstants;
import xyz.zhangxiuyan.manage.book.entity.BookCategory;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryAmountRow;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.CompareReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.DailyAmountRow;
import xyz.zhangxiuyan.manage.book.entity.vo.MonthlyReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.SummaryRow;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookCategoryMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookReportMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.book.service.ReportService;
import xyz.zhangxiuyan.manage.book.util.MonthUtils;
import xyz.zhangxiuyan.manage.book.util.Numbers;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private final BookMemberService bookMemberService;
    private final BookReportMapper reportMapper;
    private final BookCategoryMapper categoryMapper;

    @Override
    public MonthlyReportVO monthly(Long bookId, String month, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        YearMonth yearMonth = MonthUtils.parse(month);
        LocalDate start = MonthUtils.startOf(yearMonth);
        LocalDate end = MonthUtils.endExclusiveOf(yearMonth);

        SummaryRow summary = reportMapper.selectSummary(bookId, start, end);
        Map<LocalDate, DailyAmountRow> daily = reportMapper.selectDailyAmounts(bookId, start, end).stream()
                .collect(Collectors.toMap(DailyAmountRow::getDate, Function.identity(), (a, b) -> a));

        List<MonthlyReportVO.DayAmount> days = new ArrayList<>(yearMonth.lengthOfMonth());
        for (int dayOfMonth = 1; dayOfMonth <= yearMonth.lengthOfMonth(); dayOfMonth++) {
            LocalDate date = yearMonth.atDay(dayOfMonth);
            DailyAmountRow row = daily.get(date);
            days.add(new MonthlyReportVO.DayAmount(
                    date,
                    row == null ? BigDecimal.ZERO : Numbers.nz(row.getIncome()),
                    row == null ? BigDecimal.ZERO : Numbers.nz(row.getExpense())));
        }

        BigDecimal income = summary == null ? BigDecimal.ZERO : Numbers.nz(summary.getIncome());
        BigDecimal expense = summary == null ? BigDecimal.ZERO : Numbers.nz(summary.getExpense());
        return new MonthlyReportVO(yearMonth.toString(), income, expense, income.subtract(expense), days);
    }

    @Override
    public List<CategoryReportVO> category(Long bookId, String month, String type, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        YearMonth yearMonth = MonthUtils.parse(month);
        String reportType = StringUtils.isBlank(type) ? BookConstants.TYPE_EXPENSE : type.trim();
        if (!BookConstants.TYPE_INCOME.equals(reportType) && !BookConstants.TYPE_EXPENSE.equals(reportType)) {
            throw new BusinessException(BookErrorCode.TRANSACTION_TYPE_INVALID);
        }

        Map<Long, BookCategory> categories = categoryMapper.selectList(new LambdaQueryWrapper<BookCategory>()
                        .eq(BookCategory::getBookId, bookId)
                        .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED))
                .stream()
                .collect(Collectors.toMap(BookCategory::getId, Function.identity(), (a, b) -> a));

        Map<Long, BigDecimal> rootAmounts = new LinkedHashMap<>();
        for (CategoryAmountRow row : reportMapper.selectCategoryAmounts(bookId,
                MonthUtils.startOf(yearMonth), MonthUtils.endExclusiveOf(yearMonth), reportType)) {
            BookCategory category = categories.get(row.getCategoryId());
            Long rootId = (category == null || category.getParentId() == null || category.getParentId() == 0)
                    ? row.getCategoryId()
                    : category.getParentId();
            rootAmounts.merge(rootId, Numbers.nz(row.getAmount()), BigDecimal::add);
        }

        BigDecimal total = rootAmounts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return rootAmounts.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .map(entry -> {
                    BookCategory root = categories.get(entry.getKey());
                    BigDecimal percent = total.signum() == 0
                            ? BigDecimal.ZERO
                            : entry.getValue().multiply(Numbers.HUNDRED).divide(total, 1, RoundingMode.HALF_UP);
                    return new CategoryReportVO(
                            String.valueOf(entry.getKey()),
                            root == null ? "未分类" : root.getName(),
                            entry.getValue(),
                            percent);
                })
                .toList();
    }

    @Override
    public CompareReportVO compare(Long bookId, String month, Integer day, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        YearMonth yearMonth = MonthUtils.parse(month);
        YearMonth previousMonth = yearMonth.minusMonths(1);

        int dayOfMonth;
        if (day != null && day >= 1) {
            dayOfMonth = Math.min(day, yearMonth.lengthOfMonth());
        } else if (YearMonth.now().equals(yearMonth)) {
            dayOfMonth = Math.min(LocalDate.now().getDayOfMonth(), yearMonth.lengthOfMonth());
        } else {
            dayOfMonth = yearMonth.lengthOfMonth();
        }

        LocalDate current = yearMonth.atDay(dayOfMonth);
        LocalDate previous = previousMonth.atDay(Math.min(dayOfMonth, previousMonth.lengthOfMonth()));

        SummaryRow currentSummary = reportMapper.selectDayAmount(bookId, current);
        SummaryRow previousSummary = reportMapper.selectDayAmount(bookId, previous);

        BigDecimal income = currentSummary == null ? BigDecimal.ZERO : Numbers.nz(currentSummary.getIncome());
        BigDecimal expense = currentSummary == null ? BigDecimal.ZERO : Numbers.nz(currentSummary.getExpense());
        BigDecimal prevIncome = previousSummary == null ? BigDecimal.ZERO : Numbers.nz(previousSummary.getIncome());
        BigDecimal prevExpense = previousSummary == null ? BigDecimal.ZERO : Numbers.nz(previousSummary.getExpense());

        return new CompareReportVO(current, previous,
                income, expense, prevIncome, prevExpense,
                ratio(income, prevIncome), ratio(expense, prevExpense));
    }

    private static BigDecimal ratio(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.signum() == 0) {
            return null;
        }
        return current.multiply(Numbers.HUNDRED).divide(previous, 1, RoundingMode.HALF_UP);
    }
}
