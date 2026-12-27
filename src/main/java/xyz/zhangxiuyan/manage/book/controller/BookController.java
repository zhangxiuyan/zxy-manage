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
import xyz.zhangxiuyan.manage.book.entity.dto.BookCreateDTO;
import xyz.zhangxiuyan.manage.book.entity.dto.BookUpdateDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.BookVO;
import xyz.zhangxiuyan.manage.book.service.BookService;
import xyz.zhangxiuyan.manage.book.util.CurrentUser;
import xyz.zhangxiuyan.manage.http.BusinessResponse;

import java.util.List;

@Tag(name = "记账-账本")
@RestController
@RequestMapping("/book/books")
@RequiredArgsConstructor
public class BookController {

    private final BookService bookService;

    @Operation(summary = "我的账本列表（无账本时自动创建默认账本与种子分类）")
    @GetMapping
    public BusinessResponse<List<BookVO>> list() {
        return BusinessResponse.success(bookService.listMine(CurrentUser.id()));
    }

    @Operation(summary = "创建账本")
    @PostMapping
    public BusinessResponse<BookVO> create(@Valid @RequestBody BookCreateDTO dto) {
        return BusinessResponse.success(bookService.create(dto, CurrentUser.id()));
    }

    @Operation(summary = "更新账本（仅所有者）")
    @PutMapping("/{id}")
    public BusinessResponse<Void> update(@PathVariable("id") Long id,
                                         @Valid @RequestBody BookUpdateDTO dto) {
        bookService.update(id, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "删除账本（仅所有者，软删）")
    @DeleteMapping("/{id}")
    public BusinessResponse<Void> delete(@PathVariable("id") Long id) {
        bookService.delete(id, CurrentUser.id());
        return BusinessResponse.success(null);
    }
}
