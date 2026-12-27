package xyz.zhangxiuyan.manage.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.book.constants.BookConstants;
import xyz.zhangxiuyan.manage.book.entity.BookBudget;
import xyz.zhangxiuyan.manage.book.entity.BookCategory;
import xyz.zhangxiuyan.manage.book.entity.BookTransaction;
import xyz.zhangxiuyan.manage.book.entity.dto.CategorySaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryVO;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookBudgetMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookCategoryMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTransactionMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.book.service.CategoryService;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final BookCategoryMapper categoryMapper;
    private final BookTransactionMapper transactionMapper;
    private final BookBudgetMapper budgetMapper;
    private final BookMemberService bookMemberService;

    @Override
    public List<CategoryVO> tree(Long bookId, String type, Long userId) {
        bookMemberService.requireMember(bookId, userId);

        LambdaQueryWrapper<BookCategory> wrapper = new LambdaQueryWrapper<BookCategory>()
                .eq(BookCategory::getBookId, bookId)
                .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED)
                .orderByAsc(BookCategory::getSort)
                .orderByAsc(BookCategory::getId);
        if (StringUtils.isNotBlank(type)) {
            wrapper.eq(BookCategory::getType, type.trim());
        }

        List<BookCategory> categories = categoryMapper.selectList(wrapper);
        Map<Long, CategoryVO> nodeMap = new LinkedHashMap<>();
        for (BookCategory category : categories) {
            nodeMap.put(category.getId(), toVO(category));
        }

        List<CategoryVO> roots = new ArrayList<>();
        for (BookCategory category : categories) {
            CategoryVO node = nodeMap.get(category.getId());
            Long parentId = category.getParentId();
            if (parentId == null || parentId == 0) {
                roots.add(node);
                continue;
            }
            CategoryVO parent = nodeMap.get(parentId);
            if (parent == null) {
                roots.add(node);
            } else {
                if (parent.getChildren() == null) {
                    parent.setChildren(new ArrayList<>());
                }
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    @Override
    public void create(Long bookId, CategorySaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        String type = validateType(dto.type());

        Long parentId = dto.parentId() == null ? BookConstants.ROOT_CATEGORY_ID : dto.parentId();
        if (parentId != 0) {
            BookCategory parent = requireCategory(bookId, parentId);
            if (parent.getParentId() != null && parent.getParentId() != 0) {
                throw new BusinessException(BookErrorCode.CATEGORY_LEVEL_EXCEEDED);
            }
            if (!type.equals(parent.getType())) {
                throw new BusinessException(BookErrorCode.CATEGORY_TYPE_MISMATCH);
            }
        }

        BookCategory category = new BookCategory();
        category.setBookId(bookId);
        category.setName(dto.name().trim());
        category.setType(type);
        category.setParentId(parentId);
        category.setIcon(dto.icon());
        category.setSort(dto.sort() == null ? 0 : dto.sort());
        category.setEnabled(normalizeEnabled(dto.enabled()));
        category.setDeleted(BookConstants.NOT_DELETED);
        categoryMapper.insert(category);
    }

    @Override
    public void update(Long bookId, Long categoryId, CategorySaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        requireCategory(bookId, categoryId);
        validateType(dto.type());

        // 分类类型与父级关系创建后不可变更，避免历史流水/预算的口径漂移
        categoryMapper.update(null, new LambdaUpdateWrapper<BookCategory>()
                .set(BookCategory::getName, dto.name().trim())
                .set(BookCategory::getIcon, dto.icon())
                .set(BookCategory::getSort, dto.sort() == null ? 0 : dto.sort())
                .set(BookCategory::getEnabled, normalizeEnabled(dto.enabled()))
                .set(BookCategory::getUpdateTime, LocalDateTime.now())
                .eq(BookCategory::getId, categoryId)
                .eq(BookCategory::getBookId, bookId)
                .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED));
    }

    @Override
    public void delete(Long bookId, Long categoryId, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        requireCategory(bookId, categoryId);

        Long children = categoryMapper.selectCount(new LambdaQueryWrapper<BookCategory>()
                .eq(BookCategory::getBookId, bookId)
                .eq(BookCategory::getParentId, categoryId)
                .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED));
        if (children != null && children > 0) {
            throw new BusinessException(BookErrorCode.CATEGORY_HAS_CHILDREN);
        }

        Long transactionRefs = transactionMapper.selectCount(new LambdaQueryWrapper<BookTransaction>()
                .eq(BookTransaction::getBookId, bookId)
                .eq(BookTransaction::getCategoryId, categoryId)
                .eq(BookTransaction::getDeleted, BookConstants.NOT_DELETED));
        Long budgetRefs = budgetMapper.selectCount(new LambdaQueryWrapper<BookBudget>()
                .eq(BookBudget::getBookId, bookId)
                .eq(BookBudget::getCategoryId, categoryId)
                .eq(BookBudget::getDeleted, BookConstants.NOT_DELETED));
        if ((transactionRefs != null && transactionRefs > 0) || (budgetRefs != null && budgetRefs > 0)) {
            throw new BusinessException(BookErrorCode.CATEGORY_IN_USE);
        }

        categoryMapper.update(null, new LambdaUpdateWrapper<BookCategory>()
                .set(BookCategory::getDeleted, BookConstants.DELETED)
                .set(BookCategory::getUpdateTime, LocalDateTime.now())
                .eq(BookCategory::getId, categoryId)
                .eq(BookCategory::getBookId, bookId)
                .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED));
    }

    private BookCategory requireCategory(Long bookId, Long categoryId) {
        BookCategory category = categoryMapper.selectOne(new LambdaQueryWrapper<BookCategory>()
                .eq(BookCategory::getId, categoryId)
                .eq(BookCategory::getBookId, bookId)
                .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED));
        if (category == null) {
            throw new BusinessException(BookErrorCode.CATEGORY_NOT_FOUND);
        }
        return category;
    }

    private static String validateType(String type) {
        String value = type == null ? "" : type.trim();
        if (!BookConstants.TYPE_INCOME.equals(value) && !BookConstants.TYPE_EXPENSE.equals(value)) {
            throw new BusinessException(BookErrorCode.CATEGORY_TYPE_INVALID);
        }
        return value;
    }

    private static int normalizeEnabled(Integer enabled) {
        return enabled != null && enabled == BookConstants.DISABLED ? BookConstants.DISABLED : BookConstants.ENABLED;
    }

    private static CategoryVO toVO(BookCategory category) {
        CategoryVO vo = new CategoryVO();
        vo.setId(String.valueOf(category.getId()));
        vo.setName(category.getName());
        vo.setType(category.getType());
        vo.setParentId(String.valueOf(category.getParentId() == null ? 0L : category.getParentId()));
        vo.setIcon(category.getIcon());
        vo.setSort(category.getSort());
        vo.setEnabled(category.getEnabled());
        return vo;
    }
}
