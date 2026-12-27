package xyz.zhangxiuyan.manage.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.zhangxiuyan.manage.book.constants.BookConstants;
import xyz.zhangxiuyan.manage.book.entity.BookBudget;
import xyz.zhangxiuyan.manage.book.entity.BookCategory;
import xyz.zhangxiuyan.manage.book.entity.dto.BudgetSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.BudgetVO;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryAmountRow;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookBudgetMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookCategoryMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookReportMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.book.service.BudgetService;
import xyz.zhangxiuyan.manage.book.util.MonthUtils;
import xyz.zhangxiuyan.manage.book.util.Numbers;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BudgetServiceImpl implements BudgetService {

    private final BookBudgetMapper budgetMapper;
    private final BookCategoryMapper categoryMapper;
    private final BookReportMapper reportMapper;
    private final BookMemberService bookMemberService;

    @Override
    public List<BudgetVO> list(Long bookId, String month, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        YearMonth yearMonth = MonthUtils.parse(month == null || month.isBlank()
                ? YearMonth.now().toString()
                : month);

        List<BookBudget> budgets = budgetMapper.selectList(new LambdaQueryWrapper<BookBudget>()
                .eq(BookBudget::getBookId, bookId)
                .eq(BookBudget::getMonth, yearMonth.toString())
                .eq(BookBudget::getDeleted, BookConstants.NOT_DELETED)
                .orderByAsc(BookBudget::getCreateTime));

        Map<Long, BookCategory> categories = categoryMapper.selectList(new LambdaQueryWrapper<BookCategory>()
                        .eq(BookCategory::getBookId, bookId)
                        .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED))
                .stream()
                .collect(Collectors.toMap(BookCategory::getId, Function.identity(), (a, b) -> a));
        Map<Long, BigDecimal> expenseByCategory = categoryExpense(bookId, yearMonth);

        return budgets.stream().map(budget -> {
            BookCategory category = categories.get(budget.getCategoryId());
            BigDecimal used = usageOf(budget.getCategoryId(), categories, expenseByCategory);
            BigDecimal percent = null;
            if (budget.getAmount() != null && budget.getAmount().signum() > 0) {
                percent = used.multiply(Numbers.HUNDRED).divide(budget.getAmount(), 1, RoundingMode.HALF_UP);
            }
            return new BudgetVO(
                    String.valueOf(budget.getId()),
                    String.valueOf(budget.getCategoryId()),
                    category == null ? null : category.getName(),
                    budget.getMonth(),
                    budget.getAmount(),
                    used,
                    percent);
        }).toList();
    }

    @Override
    @Transactional
    public void upsert(Long bookId, BudgetSaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        YearMonth yearMonth = MonthUtils.parse(dto.month());
        if (dto.amount() == null || dto.amount().signum() <= 0) {
            throw new BusinessException(BookErrorCode.BUDGET_AMOUNT_INVALID);
        }

        BookCategory category = categoryMapper.selectOne(new LambdaQueryWrapper<BookCategory>()
                .eq(BookCategory::getId, dto.categoryId())
                .eq(BookCategory::getBookId, bookId)
                .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED));
        if (category == null) {
            throw new BusinessException(BookErrorCode.CATEGORY_NOT_FOUND);
        }
        if (!BookConstants.TYPE_EXPENSE.equals(category.getType())) {
            throw new BusinessException(BookErrorCode.BUDGET_CATEGORY_NOT_EXPENSE);
        }

        String month = yearMonth.toString();
        BookBudget existing = budgetMapper.selectOne(new LambdaQueryWrapper<BookBudget>()
                .eq(BookBudget::getBookId, bookId)
                .eq(BookBudget::getCategoryId, dto.categoryId())
                .eq(BookBudget::getMonth, month)
                .eq(BookBudget::getDeleted, BookConstants.NOT_DELETED));
        if (existing != null) {
            budgetMapper.update(null, new LambdaUpdateWrapper<BookBudget>()
                    .set(BookBudget::getAmount, dto.amount())
                    .set(BookBudget::getUpdateTime, LocalDateTime.now())
                    .eq(BookBudget::getId, existing.getId()));
            return;
        }

        BookBudget budget = new BookBudget();
        budget.setBookId(bookId);
        budget.setCategoryId(dto.categoryId());
        budget.setMonth(month);
        budget.setAmount(dto.amount());
        budget.setDeleted(BookConstants.NOT_DELETED);
        budgetMapper.insert(budget);
    }

    @Override
    public void delete(Long bookId, Long budgetId, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        BookBudget existing = budgetMapper.selectOne(new LambdaQueryWrapper<BookBudget>()
                .eq(BookBudget::getId, budgetId)
                .eq(BookBudget::getBookId, bookId)
                .eq(BookBudget::getDeleted, BookConstants.NOT_DELETED));
        if (existing == null) {
            throw new BusinessException(BookErrorCode.BUDGET_NOT_FOUND);
        }

        budgetMapper.update(null, new LambdaUpdateWrapper<BookBudget>()
                .set(BookBudget::getDeleted, BookConstants.DELETED)
                .set(BookBudget::getUpdateTime, LocalDateTime.now())
                .eq(BookBudget::getId, budgetId)
                .eq(BookBudget::getBookId, bookId)
                .eq(BookBudget::getDeleted, BookConstants.NOT_DELETED));
    }

    private Map<Long, BigDecimal> categoryExpense(Long bookId, YearMonth month) {
        return reportMapper.selectCategoryAmounts(bookId,
                        MonthUtils.startOf(month), MonthUtils.endExclusiveOf(month), BookConstants.TYPE_EXPENSE)
                .stream()
                .collect(Collectors.toMap(CategoryAmountRow::getCategoryId,
                        row -> Numbers.nz(row.getAmount()), BigDecimal::add));
    }

    /**
     * 分类的已用金额：自身支出 + 其子分类支出（分类最多两级）。
     */
    static BigDecimal usageOf(Long categoryId,
                              Map<Long, BookCategory> categories,
                              Map<Long, BigDecimal> expenseByCategory) {
        BigDecimal sum = Numbers.nz(expenseByCategory.get(categoryId));
        for (Map.Entry<Long, BigDecimal> entry : expenseByCategory.entrySet()) {
            BookCategory category = categories.get(entry.getKey());
            if (category != null && categoryId.equals(category.getParentId())) {
                sum = sum.add(Numbers.nz(entry.getValue()));
            }
        }
        return sum;
    }
}
