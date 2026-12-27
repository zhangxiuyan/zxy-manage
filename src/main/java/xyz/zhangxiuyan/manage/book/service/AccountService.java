package xyz.zhangxiuyan.manage.book.service;

import xyz.zhangxiuyan.manage.book.entity.dto.AccountSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.AccountVO;

import java.util.List;

public interface AccountService {

    List<AccountVO> list(Long bookId, Long userId);

    void create(Long bookId, AccountSaveDTO dto, Long userId);

    void update(Long bookId, Long accountId, AccountSaveDTO dto, Long userId);

    void delete(Long bookId, Long accountId, Long userId);
}
