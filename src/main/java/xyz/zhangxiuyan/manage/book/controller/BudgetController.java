package xyz.zhangxiuyan.manage.book.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.book.entity.dto.BudgetSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.BudgetVO;
import xyz.zhangxiuyan.manage.book.service.BudgetService;
import xyz.zhangxiuyan.manage.book.util.CurrentUser;
import xyz.zhangxiuyan.manage.http.BusinessResponse;

import java.util.List;

@Tag(name = "记账-预算")
@RestController
@RequestMapping("/book/books/{bookId}/budgets")
@RequiredArgsConstructor
public class BudgetController {

    private final BudgetService budgetService;

    @Operation(summary = "某月预算列表（含已用金额与使用率）")
    @GetMapping
    public BusinessResponse<List<BudgetVO>> list(@PathVariable("bookId") Long bookId,
                                                 @RequestParam(value = "month", required = false) String month) {
        return BusinessResponse.success(budgetService.list(bookId, month, CurrentUser.id()));
    }

    @Operation(summary = "新增或更新预算")
    @PostMapping
    public BusinessResponse<Void> upsert(@PathVariable("bookId") Long bookId,
                                         @Valid @RequestBody BudgetSaveDTO dto) {
        budgetService.upsert(bookId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "删除预算")
    @DeleteMapping("/{budgetId}")
    public BusinessResponse<Void> delete(@PathVariable("bookId") Long bookId,
                                         @PathVariable("budgetId") Long budgetId) {
        budgetService.delete(bookId, budgetId, CurrentUser.id());
        return BusinessResponse.success(null);
    }
}
