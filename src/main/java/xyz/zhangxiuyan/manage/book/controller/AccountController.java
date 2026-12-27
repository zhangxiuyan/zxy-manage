package xyz.zhangxiuyan.manage.book.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.book.entity.dto.AccountSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.AccountVO;
import xyz.zhangxiuyan.manage.book.service.AccountService;
import xyz.zhangxiuyan.manage.book.util.CurrentUser;
import xyz.zhangxiuyan.manage.http.BusinessResponse;

import java.util.List;

@Tag(name = "记账-账户")
@RestController
@RequestMapping("/book/books/{bookId}/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @Operation(summary = "账户列表（含实时余额）")
    @GetMapping
    public BusinessResponse<List<AccountVO>> list(@PathVariable("bookId") Long bookId) {
        return BusinessResponse.success(accountService.list(bookId, CurrentUser.id()));
    }

    @Operation(summary = "创建账户")
    @PostMapping
    public BusinessResponse<Void> create(@PathVariable("bookId") Long bookId,
                                         @Valid @RequestBody AccountSaveDTO dto) {
        accountService.create(bookId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "更新账户")
    @PutMapping("/{accountId}")
    public BusinessResponse<Void> update(@PathVariable("bookId") Long bookId,
                                         @PathVariable("accountId") Long accountId,
                                         @Valid @RequestBody AccountSaveDTO dto) {
        accountService.update(bookId, accountId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "删除账户（有流水引用时拒绝）")
    @DeleteMapping("/{accountId}")
    public BusinessResponse<Void> delete(@PathVariable("bookId") Long bookId,
                                         @PathVariable("accountId") Long accountId) {
        accountService.delete(bookId, accountId, CurrentUser.id());
        return BusinessResponse.success(null);
    }
}
