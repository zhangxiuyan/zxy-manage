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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.book.entity.dto.CategorySaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryVO;
import xyz.zhangxiuyan.manage.book.service.CategoryService;
import xyz.zhangxiuyan.manage.book.util.CurrentUser;
import xyz.zhangxiuyan.manage.http.BusinessResponse;

import java.util.List;

@Tag(name = "记账-分类")
@RestController
@RequestMapping("/book/books/{bookId}/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @Operation(summary = "分类树（两级）")
    @GetMapping
    public BusinessResponse<List<CategoryVO>> tree(@PathVariable("bookId") Long bookId,
                                                   @RequestParam(value = "type", required = false) String type) {
        return BusinessResponse.success(categoryService.tree(bookId, type, CurrentUser.id()));
    }

    @Operation(summary = "创建分类")
    @PostMapping
    public BusinessResponse<Void> create(@PathVariable("bookId") Long bookId,
                                         @Valid @RequestBody CategorySaveDTO dto) {
        categoryService.create(bookId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "更新分类（不可变更类型与父级）")
    @PutMapping("/{categoryId}")
    public BusinessResponse<Void> update(@PathVariable("bookId") Long bookId,
                                         @PathVariable("categoryId") Long categoryId,
                                         @Valid @RequestBody CategorySaveDTO dto) {
        categoryService.update(bookId, categoryId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "删除分类（有子分类/流水/预算引用时拒绝）")
    @DeleteMapping("/{categoryId}")
    public BusinessResponse<Void> delete(@PathVariable("bookId") Long bookId,
                                         @PathVariable("categoryId") Long categoryId) {
        categoryService.delete(bookId, categoryId, CurrentUser.id());
        return BusinessResponse.success(null);
    }
}
