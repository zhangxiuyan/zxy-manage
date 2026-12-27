package xyz.zhangxiuyan.manage.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.zhangxiuyan.manage.book.constants.BookConstants;
import xyz.zhangxiuyan.manage.book.entity.BookAccount;
import xyz.zhangxiuyan.manage.book.entity.BookCategory;
import xyz.zhangxiuyan.manage.book.entity.BookTag;
import xyz.zhangxiuyan.manage.book.entity.BookTransaction;
import xyz.zhangxiuyan.manage.book.entity.BookTransactionTag;
import xyz.zhangxiuyan.manage.book.entity.dto.TransactionQueryDTO;
import xyz.zhangxiuyan.manage.book.entity.dto.TransactionSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.TagVO;
import xyz.zhangxiuyan.manage.book.entity.vo.TransactionVO;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookAccountMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookCategoryMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTagMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTransactionMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTransactionTagMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.book.service.TransactionService;
import xyz.zhangxiuyan.manage.book.util.MonthUtils;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TransactionServiceImpl implements TransactionService {

    private final BookTransactionMapper transactionMapper;
    private final BookTransactionTagMapper transactionTagMapper;
    private final BookAccountMapper accountMapper;
    private final BookCategoryMapper categoryMapper;
    private final BookTagMapper tagMapper;
    private final BookMemberService bookMemberService;

    @Override
    public IPage<TransactionVO> page(Long bookId, TransactionQueryDTO query, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        Page<BookTransaction> page = new Page<>(query.effectivePage(), query.effectiveSize());
        IPage<BookTransaction> result = transactionMapper.selectPage(page, buildQuery(bookId, query)
                .orderByDesc(BookTransaction::getTransactionDate)
                .orderByDesc(BookTransaction::getCreateTime)
                .orderByDesc(BookTransaction::getId));

        Page<TransactionVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(toVOs(bookId, result.getRecords()));
        return voPage;
    }

    @Override
    public TransactionVO get(Long bookId, Long transactionId, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        BookTransaction transaction = requireTransaction(bookId, transactionId);
        return toVOs(bookId, List.of(transaction)).get(0);
    }

    @Override
    @Transactional
    public void create(Long bookId, TransactionSaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        validateSave(bookId, dto);

        BookTransaction transaction = new BookTransaction();
        transaction.setBookId(bookId);
        applyFields(transaction, dto);
        transaction.setDeleted(BookConstants.NOT_DELETED);
        transactionMapper.insert(transaction);

        saveTags(transaction.getId(), dto.tagIds());
    }

    @Override
    @Transactional
    public void update(Long bookId, Long transactionId, TransactionSaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        requireTransaction(bookId, transactionId);
        validateSave(bookId, dto);

        boolean transfer = BookConstants.TYPE_TRANSFER.equals(dto.type().trim());
        transactionMapper.update(null, new LambdaUpdateWrapper<BookTransaction>()
                .set(BookTransaction::getType, dto.type().trim())
                .set(BookTransaction::getAccountId, dto.accountId())
                .set(BookTransaction::getTargetAccountId, transfer ? dto.targetAccountId() : null)
                .set(BookTransaction::getCategoryId, transfer ? null : dto.categoryId())
                .set(BookTransaction::getAmount, dto.amount())
                .set(BookTransaction::getTransactionDate, dto.transactionDate())
                .set(BookTransaction::getNote, dto.note())
                .set(BookTransaction::getUpdateTime, LocalDateTime.now())
                .eq(BookTransaction::getId, transactionId)
                .eq(BookTransaction::getBookId, bookId)
                .eq(BookTransaction::getDeleted, BookConstants.NOT_DELETED));

        replaceTags(transactionId, dto.tagIds());
    }

    @Override
    @Transactional
    public void delete(Long bookId, Long transactionId, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        requireTransaction(bookId, transactionId);

        transactionMapper.update(null, new LambdaUpdateWrapper<BookTransaction>()
                .set(BookTransaction::getDeleted, BookConstants.DELETED)
                .set(BookTransaction::getUpdateTime, LocalDateTime.now())
                .eq(BookTransaction::getId, transactionId)
                .eq(BookTransaction::getBookId, bookId)
                .eq(BookTransaction::getDeleted, BookConstants.NOT_DELETED));

        deleteTags(transactionId);
    }

    @Override
    public byte[] exportCsv(Long bookId, TransactionQueryDTO query, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        List<BookTransaction> rows = transactionMapper.selectList(buildQuery(bookId, query)
                .orderByDesc(BookTransaction::getTransactionDate)
                .orderByDesc(BookTransaction::getCreateTime)
                .orderByDesc(BookTransaction::getId));

        StringBuilder sb = new StringBuilder("﻿");
        sb.append("日期,类型,分类,账户,目标账户,金额,标签,备注\r\n");
        for (TransactionVO vo : toVOs(bookId, rows)) {
            String tags = vo.tags() == null
                    ? ""
                    : vo.tags().stream().map(TagVO::name).collect(Collectors.joining(";"));
            sb.append(csv(vo.transactionDate() == null ? null : vo.transactionDate().toString())).append(',')
                    .append(csv(typeLabel(vo.type()))).append(',')
                    .append(csv(vo.categoryName())).append(',')
                    .append(csv(vo.accountName())).append(',')
                    .append(csv(vo.targetAccountName())).append(',')
                    .append(csv(vo.amount().toPlainString())).append(',')
                    .append(csv(tags)).append(',')
                    .append(csv(vo.note())).append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private LambdaQueryWrapper<BookTransaction> buildQuery(Long bookId, TransactionQueryDTO query) {
        LambdaQueryWrapper<BookTransaction> wrapper = new LambdaQueryWrapper<BookTransaction>()
                .eq(BookTransaction::getBookId, bookId)
                .eq(BookTransaction::getDeleted, BookConstants.NOT_DELETED);

        if (StringUtils.isNotBlank(query.month())) {
            YearMonth month = MonthUtils.parse(query.month());
            wrapper.ge(BookTransaction::getTransactionDate, MonthUtils.startOf(month))
                    .lt(BookTransaction::getTransactionDate, MonthUtils.endExclusiveOf(month));
        } else {
            if (query.startDate() != null) {
                wrapper.ge(BookTransaction::getTransactionDate, query.startDate());
            }
            if (query.endDate() != null) {
                wrapper.lt(BookTransaction::getTransactionDate, query.endDate().plusDays(1));
            }
        }
        if (StringUtils.isNotBlank(query.type())) {
            wrapper.eq(BookTransaction::getType, query.type().trim());
        }
        if (query.accountId() != null) {
            wrapper.and(w -> w.eq(BookTransaction::getAccountId, query.accountId())
                    .or()
                    .eq(BookTransaction::getTargetAccountId, query.accountId()));
        }
        if (query.categoryId() != null) {
            wrapper.eq(BookTransaction::getCategoryId, query.categoryId());
        }
        if (query.tagId() != null) {
            // tagId 为 Long，直接拼接无注入风险
            wrapper.inSql(BookTransaction::getId,
                    "SELECT transaction_id FROM book_transaction_tag WHERE tag_id = " + query.tagId());
        }
        if (StringUtils.isNotBlank(query.keyword())) {
            wrapper.like(BookTransaction::getNote, query.keyword().trim());
        }
        return wrapper;
    }

    private void validateSave(Long bookId, TransactionSaveDTO dto) {
        String type = dto.type() == null ? null : dto.type().trim();
        if (!BookConstants.TRANSACTION_TYPES.contains(type)) {
            throw new BusinessException(BookErrorCode.TRANSACTION_TYPE_INVALID);
        }
        BigDecimal amount = dto.amount();
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new BusinessException(BookErrorCode.INVALID_AMOUNT);
        }
        if (dto.transactionDate() == null) {
            throw new BusinessException(BookErrorCode.TRANSACTION_DATE_REQUIRED);
        }

        if (BookConstants.TYPE_TRANSFER.equals(type)) {
            if (dto.accountId() == null || dto.targetAccountId() == null) {
                throw new BusinessException(BookErrorCode.TRANSACTION_ACCOUNT_REQUIRED);
            }
            if (Objects.equals(dto.accountId(), dto.targetAccountId())) {
                throw new BusinessException(BookErrorCode.INVALID_TRANSFER);
            }
            requireAccount(bookId, dto.accountId());
            requireAccount(bookId, dto.targetAccountId());
        } else {
            if (dto.accountId() == null) {
                throw new BusinessException(BookErrorCode.TRANSACTION_ACCOUNT_REQUIRED);
            }
            requireAccount(bookId, dto.accountId());
            if (dto.categoryId() == null) {
                throw new BusinessException(BookErrorCode.TRANSACTION_CATEGORY_REQUIRED);
            }
            BookCategory category = categoryMapper.selectOne(new LambdaQueryWrapper<BookCategory>()
                    .eq(BookCategory::getId, dto.categoryId())
                    .eq(BookCategory::getBookId, bookId)
                    .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED));
            if (category == null) {
                throw new BusinessException(BookErrorCode.CATEGORY_NOT_FOUND);
            }
            if (!type.equals(category.getType())) {
                throw new BusinessException(BookErrorCode.CATEGORY_TYPE_MISMATCH);
            }
        }

        List<Long> tagIds = distinctTagIds(dto.tagIds());
        if (!tagIds.isEmpty()) {
            Long found = tagMapper.selectCount(new LambdaQueryWrapper<BookTag>()
                    .eq(BookTag::getBookId, bookId)
                    .eq(BookTag::getDeleted, BookConstants.NOT_DELETED)
                    .in(BookTag::getId, tagIds));
            if (found == null || found != tagIds.size()) {
                throw new BusinessException(BookErrorCode.TAG_NOT_FOUND);
            }
        }
    }

    private void applyFields(BookTransaction transaction, TransactionSaveDTO dto) {
        String type = dto.type().trim();
        boolean transfer = BookConstants.TYPE_TRANSFER.equals(type);
        transaction.setType(type);
        transaction.setAccountId(dto.accountId());
        transaction.setTargetAccountId(transfer ? dto.targetAccountId() : null);
        transaction.setCategoryId(transfer ? null : dto.categoryId());
        transaction.setAmount(dto.amount());
        transaction.setTransactionDate(dto.transactionDate());
        transaction.setNote(dto.note());
    }

    private void saveTags(Long transactionId, List<Long> tagIds) {
        for (Long tagId : distinctTagIds(tagIds)) {
            BookTransactionTag join = new BookTransactionTag();
            join.setTransactionId(transactionId);
            join.setTagId(tagId);
            transactionTagMapper.insert(join);
        }
    }

    private void replaceTags(Long transactionId, List<Long> tagIds) {
        deleteTags(transactionId);
        saveTags(transactionId, tagIds);
    }

    private void deleteTags(Long transactionId) {
        transactionTagMapper.delete(new LambdaQueryWrapper<BookTransactionTag>()
                .eq(BookTransactionTag::getTransactionId, transactionId));
    }

    private static List<Long> distinctTagIds(List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        return tagIds.stream().filter(Objects::nonNull).distinct().toList();
    }

    private BookAccount requireAccount(Long bookId, Long accountId) {
        BookAccount account = accountMapper.selectOne(new LambdaQueryWrapper<BookAccount>()
                .eq(BookAccount::getId, accountId)
                .eq(BookAccount::getBookId, bookId)
                .eq(BookAccount::getDeleted, BookConstants.NOT_DELETED));
        if (account == null) {
            throw new BusinessException(BookErrorCode.ACCOUNT_NOT_FOUND);
        }
        return account;
    }

    private BookTransaction requireTransaction(Long bookId, Long transactionId) {
        BookTransaction transaction = transactionMapper.selectOne(new LambdaQueryWrapper<BookTransaction>()
                .eq(BookTransaction::getId, transactionId)
                .eq(BookTransaction::getBookId, bookId)
                .eq(BookTransaction::getDeleted, BookConstants.NOT_DELETED));
        if (transaction == null) {
            throw new BusinessException(BookErrorCode.TRANSACTION_NOT_FOUND);
        }
        return transaction;
    }

    private List<TransactionVO> toVOs(Long bookId, List<BookTransaction> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Map<Long, BookAccount> accounts = accountMapper.selectList(new LambdaQueryWrapper<BookAccount>()
                        .eq(BookAccount::getBookId, bookId)
                        .eq(BookAccount::getDeleted, BookConstants.NOT_DELETED))
                .stream()
                .collect(Collectors.toMap(BookAccount::getId, Function.identity(), (a, b) -> a));
        Map<Long, BookCategory> categories = categoryMapper.selectList(new LambdaQueryWrapper<BookCategory>()
                        .eq(BookCategory::getBookId, bookId)
                        .eq(BookCategory::getDeleted, BookConstants.NOT_DELETED))
                .stream()
                .collect(Collectors.toMap(BookCategory::getId, Function.identity(), (a, b) -> a));
        Map<Long, BookTag> tags = tagMapper.selectList(new LambdaQueryWrapper<BookTag>()
                        .eq(BookTag::getBookId, bookId)
                        .eq(BookTag::getDeleted, BookConstants.NOT_DELETED))
                .stream()
                .collect(Collectors.toMap(BookTag::getId, Function.identity(), (a, b) -> a));

        List<Long> transactionIds = records.stream().map(BookTransaction::getId).toList();
        Map<Long, List<Long>> tagIdsByTransaction = transactionTagMapper.selectList(
                        new LambdaQueryWrapper<BookTransactionTag>()
                                .in(BookTransactionTag::getTransactionId, transactionIds))
                .stream()
                .collect(Collectors.groupingBy(BookTransactionTag::getTransactionId,
                        Collectors.mapping(BookTransactionTag::getTagId, Collectors.toList())));

        return records.stream()
                .map(transaction -> toVO(transaction, accounts, categories, tags,
                        tagIdsByTransaction.getOrDefault(transaction.getId(), List.of())))
                .toList();
    }

    private static TransactionVO toVO(BookTransaction transaction,
                                      Map<Long, BookAccount> accounts,
                                      Map<Long, BookCategory> categories,
                                      Map<Long, BookTag> tags,
                                      List<Long> tagIds) {
        BookAccount account = transaction.getAccountId() == null ? null : accounts.get(transaction.getAccountId());
        BookAccount targetAccount = transaction.getTargetAccountId() == null ? null : accounts.get(transaction.getTargetAccountId());
        BookCategory category = transaction.getCategoryId() == null ? null : categories.get(transaction.getCategoryId());
        List<TagVO> tagVos = tagIds.stream()
                .map(tags::get)
                .filter(Objects::nonNull)
                .map(tag -> new TagVO(String.valueOf(tag.getId()), tag.getName(), tag.getColor()))
                .toList();

        return new TransactionVO(
                String.valueOf(transaction.getId()),
                transaction.getType(),
                transaction.getAccountId() == null ? null : String.valueOf(transaction.getAccountId()),
                account == null ? null : account.getName(),
                transaction.getTargetAccountId() == null ? null : String.valueOf(transaction.getTargetAccountId()),
                targetAccount == null ? null : targetAccount.getName(),
                transaction.getCategoryId() == null ? null : String.valueOf(transaction.getCategoryId()),
                category == null ? null : category.getName(),
                transaction.getAmount(),
                transaction.getTransactionDate(),
                transaction.getNote(),
                tagVos,
                transaction.getCreateTime());
    }

    private static String typeLabel(String type) {
        return switch (type) {
            case BookConstants.TYPE_INCOME -> "收入";
            case BookConstants.TYPE_EXPENSE -> "支出";
            case BookConstants.TYPE_TRANSFER -> "转账";
            default -> type;
        };
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
