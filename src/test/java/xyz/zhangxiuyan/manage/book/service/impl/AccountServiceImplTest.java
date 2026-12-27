package xyz.zhangxiuyan.manage.book.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.book.entity.BookAccount;
import xyz.zhangxiuyan.manage.book.entity.BookMember;
import xyz.zhangxiuyan.manage.book.entity.dto.AccountSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.AccountDeltaRow;
import xyz.zhangxiuyan.manage.book.entity.vo.AccountVO;
import xyz.zhangxiuyan.manage.book.entity.vo.TransferInRow;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookAccountMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookReportMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTransactionMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceImplTest {

    @Mock
    private BookAccountMapper accountMapper;

    @Mock
    private BookTransactionMapper transactionMapper;

    @Mock
    private BookReportMapper reportMapper;

    @Mock
    private BookMemberService bookMemberService;

    @InjectMocks
    private AccountServiceImpl service;

    @BeforeEach
    void setUp() {
        when(bookMemberService.requireMember(1L, 9L)).thenReturn(new BookMember());
    }

    @Test
    @DisplayName("余额 = 初始余额 + 收入 - 支出 - 转出 + 转入")
    void list_computesBalanceFromAggregates() {
        BookAccount account = new BookAccount();
        account.setId(11L);
        account.setName("现金");
        account.setType("cash");
        account.setInitialBalance(new BigDecimal("100.00"));
        account.setEnabled(1);
        when(accountMapper.selectList(any())).thenReturn(List.of(account));

        AccountDeltaRow delta = new AccountDeltaRow();
        delta.setAccountId(11L);
        delta.setIncome(new BigDecimal("50.00"));
        delta.setExpense(new BigDecimal("20.00"));
        delta.setTransferOut(new BigDecimal("10.00"));
        when(reportMapper.selectAccountDeltas(1L)).thenReturn(List.of(delta));

        TransferInRow transferIn = new TransferInRow();
        transferIn.setAccountId(11L);
        transferIn.setAmount(new BigDecimal("5.00"));
        when(reportMapper.selectTransferIns(1L)).thenReturn(List.of(transferIn));

        List<AccountVO> result = service.list(1L, 9L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).balance()).isEqualByComparingTo("125.00");
    }

    @Test
    @DisplayName("账户被流水引用时禁止删除")
    void delete_referencedAccount_throwsAccountInUse() {
        BookAccount account = new BookAccount();
        account.setId(11L);
        when(accountMapper.selectOne(any())).thenReturn(account);
        when(transactionMapper.selectCount(any())).thenReturn(2L);

        assertThatThrownBy(() -> service.delete(1L, 11L, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.ACCOUNT_IN_USE.getCode()));
    }

    @Test
    @DisplayName("非法账户类型被拒绝")
    void create_invalidType_throwsAccountTypeInvalid() {
        AccountSaveDTO dto = new AccountSaveDTO("测试", "bitcoin", BigDecimal.ZERO, null, 0, 1);

        assertThatThrownBy(() -> service.create(1L, dto, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.ACCOUNT_TYPE_INVALID.getCode()));
    }

    @Test
    @DisplayName("同账本内账户名重复被拒绝")
    void create_duplicateName_throwsNameExists() {
        when(accountMapper.selectCount(any())).thenReturn(1L);
        AccountSaveDTO dto = new AccountSaveDTO("现金", "cash", BigDecimal.ZERO, null, 0, 1);

        assertThatThrownBy(() -> service.create(1L, dto, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.ACCOUNT_NAME_EXISTS.getCode()));
    }
}
