package xyz.zhangxiuyan.manage.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.book.constants.BookConstants;
import xyz.zhangxiuyan.manage.book.entity.BookAccount;
import xyz.zhangxiuyan.manage.book.entity.BookTransaction;
import xyz.zhangxiuyan.manage.book.entity.dto.AccountSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.AccountDeltaRow;
import xyz.zhangxiuyan.manage.book.entity.vo.AccountVO;
import xyz.zhangxiuyan.manage.book.entity.vo.TransferInRow;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookAccountMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookReportMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookTransactionMapper;
import xyz.zhangxiuyan.manage.book.service.AccountService;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.book.util.Numbers;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private final BookAccountMapper accountMapper;
    private final BookTransactionMapper transactionMapper;
    private final BookReportMapper reportMapper;
    private final BookMemberService bookMemberService;

    @Override
    public List<AccountVO> list(Long bookId, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        List<BookAccount> accounts = accountMapper.selectList(new LambdaQueryWrapper<BookAccount>()
                .eq(BookAccount::getBookId, bookId)
                .eq(BookAccount::getDeleted, BookConstants.NOT_DELETED)
                .orderByAsc(BookAccount::getSort)
                .orderByAsc(BookAccount::getId));

        Map<Long, AccountDeltaRow> deltas = reportMapper.selectAccountDeltas(bookId).stream()
                .collect(Collectors.toMap(AccountDeltaRow::getAccountId, Function.identity(), (a, b) -> a));
        Map<Long, BigDecimal> transferIns = reportMapper.selectTransferIns(bookId).stream()
                .collect(Collectors.toMap(TransferInRow::getAccountId, TransferInRow::getAmount, BigDecimal::add));

        return accounts.stream()
                .map(account -> toVO(account, computeBalance(account, deltas.get(account.getId()), transferIns.get(account.getId()))))
                .toList();
    }

    @Override
    public void create(Long bookId, AccountSaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        String name = dto.name().trim();
        String type = dto.type().trim();
        validateType(type);
        ensureNameUnique(bookId, name, null);

        BookAccount account = new BookAccount();
        account.setBookId(bookId);
        account.setName(name);
        account.setType(type);
        account.setInitialBalance(Numbers.nz(dto.initialBalance()));
        account.setIcon(dto.icon());
        account.setSort(dto.sort() == null ? 0 : dto.sort());
        account.setEnabled(normalizeEnabled(dto.enabled()));
        account.setDeleted(BookConstants.NOT_DELETED);
        accountMapper.insert(account);
    }

    @Override
    public void update(Long bookId, Long accountId, AccountSaveDTO dto, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        BookAccount existing = requireAccount(bookId, accountId);
        String name = dto.name().trim();
        String type = dto.type().trim();
        validateType(type);
        ensureNameUnique(bookId, name, existing.getId());

        accountMapper.update(null, new LambdaUpdateWrapper<BookAccount>()
                .set(BookAccount::getName, name)
                .set(BookAccount::getType, type)
                .set(BookAccount::getInitialBalance, Numbers.nz(dto.initialBalance()))
                .set(BookAccount::getIcon, dto.icon())
                .set(BookAccount::getSort, dto.sort() == null ? 0 : dto.sort())
                .set(BookAccount::getEnabled, normalizeEnabled(dto.enabled()))
                .set(BookAccount::getUpdateTime, java.time.LocalDateTime.now())
                .eq(BookAccount::getId, accountId)
                .eq(BookAccount::getBookId, bookId)
                .eq(BookAccount::getDeleted, BookConstants.NOT_DELETED));
    }

    @Override
    public void delete(Long bookId, Long accountId, Long userId) {
        bookMemberService.requireMember(bookId, userId);
        requireAccount(bookId, accountId);

        Long references = transactionMapper.selectCount(new LambdaQueryWrapper<BookTransaction>()
                .eq(BookTransaction::getBookId, bookId)
                .eq(BookTransaction::getDeleted, BookConstants.NOT_DELETED)
                .and(w -> w.eq(BookTransaction::getAccountId, accountId)
                        .or()
                        .eq(BookTransaction::getTargetAccountId, accountId)));
        if (references != null && references > 0) {
            throw new BusinessException(BookErrorCode.ACCOUNT_IN_USE);
        }

        accountMapper.update(null, new LambdaUpdateWrapper<BookAccount>()
                .set(BookAccount::getDeleted, BookConstants.DELETED)
                .set(BookAccount::getUpdateTime, java.time.LocalDateTime.now())
                .eq(BookAccount::getId, accountId)
                .eq(BookAccount::getBookId, bookId)
                .eq(BookAccount::getDeleted, BookConstants.NOT_DELETED));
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

    private void validateType(String type) {
        if (!BookConstants.ACCOUNT_TYPES.contains(type)) {
            throw new BusinessException(BookErrorCode.ACCOUNT_TYPE_INVALID);
        }
    }

    private void ensureNameUnique(Long bookId, String name, Long excludeId) {
        LambdaQueryWrapper<BookAccount> wrapper = new LambdaQueryWrapper<BookAccount>()
                .eq(BookAccount::getBookId, bookId)
                .eq(BookAccount::getName, name)
                .eq(BookAccount::getDeleted, BookConstants.NOT_DELETED);
        if (excludeId != null) {
            wrapper.ne(BookAccount::getId, excludeId);
        }
        Long count = accountMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(BookErrorCode.ACCOUNT_NAME_EXISTS);
        }
    }

    private static int normalizeEnabled(Integer enabled) {
        return enabled != null && enabled == BookConstants.DISABLED ? BookConstants.DISABLED : BookConstants.ENABLED;
    }

    private static BigDecimal computeBalance(BookAccount account, AccountDeltaRow delta, BigDecimal transferIn) {
        BigDecimal balance = Numbers.nz(account.getInitialBalance());
        if (delta != null) {
            balance = balance
                    .add(Numbers.nz(delta.getIncome()))
                    .subtract(Numbers.nz(delta.getExpense()))
                    .subtract(Numbers.nz(delta.getTransferOut()));
        }
        return balance.add(Numbers.nz(transferIn));
    }

    private static AccountVO toVO(BookAccount account, BigDecimal balance) {
        return new AccountVO(
                String.valueOf(account.getId()),
                account.getName(),
                account.getType(),
                account.getInitialBalance(),
                balance,
                account.getIcon(),
                account.getSort(),
                account.getEnabled(),
                account.getCreateTime());
    }
}
