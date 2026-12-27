package xyz.zhangxiuyan.manage.book.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.book.entity.BookAccount;
import xyz.zhangxiuyan.manage.book.entity.BookCategory;
import xyz.zhangxiuyan.manage.book.entity.BookMember;
import xyz.zhangxiuyan.manage.book.entity.BookTag;
import xyz.zhangxiuyan.manage.book.entity.BookTransaction;
import xyz.zhangxiuyan.manage.book.entity.BookTransactionTag;
import xyz.zhangxiuyan.manage.book.entity.dto.TransactionQueryDTO;
import xyz.zhangxiuyan.manage.book.entity.dto.TransactionSaveDTO;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookAccountMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookCategoryMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTagMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTransactionMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTransactionTagMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionServiceImplTest {

    private static final Long BOOK_ID = 1L;
    private static final Long USER_ID = 9L;

    @Mock
    private BookTransactionMapper transactionMapper;

    @Mock
    private BookTransactionTagMapper transactionTagMapper;

    @Mock
    private BookAccountMapper accountMapper;

    @Mock
    private BookCategoryMapper categoryMapper;

    @Mock
    private BookTagMapper tagMapper;

    @Mock
    private BookMemberService bookMemberService;

    @InjectMocks
    private TransactionServiceImpl service;

    @BeforeEach
    void setUp() {
        when(bookMemberService.requireMember(BOOK_ID, USER_ID)).thenReturn(new BookMember());
    }

    private static TransactionSaveDTO expense(BigDecimal amount) {
        return new TransactionSaveDTO("expense", 11L, null, 21L, amount,
                LocalDate.of(2026, 12, 1), "午餐", null);
    }

    @Test
    @DisplayName("转账起止账户相同被拒绝")
    void create_transferSameAccount_throwsInvalidTransfer() {
        TransactionSaveDTO dto = new TransactionSaveDTO("transfer", 11L, 11L, null,
                BigDecimal.TEN, LocalDate.of(2026, 12, 1), null, null);

        assertThatThrownBy(() -> service.create(BOOK_ID, dto, USER_ID))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.INVALID_TRANSFER.getCode()));
    }

    @Test
    @DisplayName("金额小数位超过两位被拒绝")
    void create_amountScaleTooLarge_throwsInvalidAmount() {
        TransactionSaveDTO dto = expense(new BigDecimal("10.001"));

        assertThatThrownBy(() -> service.create(BOOK_ID, dto, USER_ID))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.INVALID_AMOUNT.getCode()));
    }

    @Test
    @DisplayName("金额为负被拒绝")
    void create_negativeAmount_throwsInvalidAmount() {
        TransactionSaveDTO dto = expense(new BigDecimal("-1.00"));

        assertThatThrownBy(() -> service.create(BOOK_ID, dto, USER_ID))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.INVALID_AMOUNT.getCode()));
    }

    @Test
    @DisplayName("支出流水的分类必须是支出分类")
    void create_categoryTypeMismatch_throwsMismatch() {
        when(accountMapper.selectOne(any())).thenReturn(new BookAccount());
        BookCategory incomeCategory = new BookCategory();
        incomeCategory.setType("income");
        when(categoryMapper.selectOne(any())).thenReturn(incomeCategory);

        TransactionSaveDTO dto = expense(new BigDecimal("10.00"));

        assertThatThrownBy(() -> service.create(BOOK_ID, dto, USER_ID))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.CATEGORY_TYPE_MISMATCH.getCode()));
    }

    @Test
    @DisplayName("引用不存在于当前账本的标签被拒绝")
    void create_tagFromOtherBook_throwsTagNotFound() {
        when(accountMapper.selectOne(any())).thenReturn(new BookAccount());
        BookCategory expenseCategory = new BookCategory();
        expenseCategory.setType("expense");
        when(categoryMapper.selectOne(any())).thenReturn(expenseCategory);
        when(tagMapper.selectCount(any())).thenReturn(0L);

        TransactionSaveDTO dto = new TransactionSaveDTO("expense", 11L, null, 21L,
                new BigDecimal("10.00"), LocalDate.of(2026, 12, 1), null, List.of(31L));

        assertThatThrownBy(() -> service.create(BOOK_ID, dto, USER_ID))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.TAG_NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("合法转账入库时分类为空、目标账户保留")
    void create_validTransfer_insertsWithoutCategory() {
        when(accountMapper.selectOne(any())).thenReturn(new BookAccount());
        TransactionSaveDTO dto = new TransactionSaveDTO("transfer", 11L, 12L, 21L,
                new BigDecimal("88.00"), LocalDate.of(2026, 12, 1), null, null);

        service.create(BOOK_ID, dto, USER_ID);

        ArgumentCaptor<BookTransaction> captor = ArgumentCaptor.forClass(BookTransaction.class);
        verify(transactionMapper).insert(captor.capture());
        BookTransaction saved = captor.getValue();
        assertThat(saved.getTargetAccountId()).isEqualTo(12L);
        assertThat(saved.getCategoryId()).isNull();
        assertThat(saved.getDeleted()).isZero();
    }

    @Test
    @DisplayName("CSV 导出带 BOM、表头，并正确转义逗号与引号")
    void exportCsv_hasBomAndEscapedFields() {
        BookTransaction transaction = new BookTransaction();
        transaction.setId(100L);
        transaction.setType("expense");
        transaction.setAccountId(11L);
        transaction.setCategoryId(21L);
        transaction.setAmount(new BigDecimal("12.50"));
        transaction.setTransactionDate(LocalDate.of(2026, 12, 1));
        transaction.setNote("含\"引号\"的备注");
        when(transactionMapper.selectList(any())).thenReturn(List.of(transaction));

        BookAccount account = new BookAccount();
        account.setId(11L);
        account.setName("现金");
        when(accountMapper.selectList(any())).thenReturn(List.of(account));

        BookCategory category = new BookCategory();
        category.setId(21L);
        category.setName("餐饮");
        when(categoryMapper.selectList(any())).thenReturn(List.of(category));

        BookTag tag = new BookTag();
        tag.setId(31L);
        tag.setName("出差,报销");
        when(tagMapper.selectList(any())).thenReturn(List.of(tag));

        BookTransactionTag join = new BookTransactionTag();
        join.setTransactionId(100L);
        join.setTagId(31L);
        when(transactionTagMapper.selectList(any())).thenReturn(List.of(join));

        TransactionQueryDTO query = new TransactionQueryDTO(null, null, null, null,
                null, null, null, null, null, null);
        byte[] csv = service.exportCsv(BOOK_ID, query, USER_ID);
        String content = new String(csv, StandardCharsets.UTF_8);

        assertThat(content).startsWith("﻿");
        assertThat(content).contains("日期,类型,分类,账户,目标账户,金额,标签,备注");
        assertThat(content).contains("\"出差,报销\"");
        assertThat(content).contains("\"含\"\"引号\"\"的备注\"");
    }
}
