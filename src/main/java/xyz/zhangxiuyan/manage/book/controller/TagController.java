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
import xyz.zhangxiuyan.manage.book.entity.dto.TagSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.TagVO;
import xyz.zhangxiuyan.manage.book.service.TagService;
import xyz.zhangxiuyan.manage.book.util.CurrentUser;
import xyz.zhangxiuyan.manage.http.BusinessResponse;

import java.util.List;

@Tag(name = "记账-标签")
@RestController
@RequestMapping("/book/books/{bookId}/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    @Operation(summary = "标签列表")
    @GetMapping
    public BusinessResponse<List<TagVO>> list(@PathVariable("bookId") Long bookId) {
        return BusinessResponse.success(tagService.list(bookId, CurrentUser.id()));
    }

    @Operation(summary = "创建标签")
    @PostMapping
    public BusinessResponse<Void> create(@PathVariable("bookId") Long bookId,
                                         @Valid @RequestBody TagSaveDTO dto) {
        tagService.create(bookId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "更新标签")
    @PutMapping("/{tagId}")
    public BusinessResponse<Void> update(@PathVariable("bookId") Long bookId,
                                         @PathVariable("tagId") Long tagId,
                                         @Valid @RequestBody TagSaveDTO dto) {
        tagService.update(bookId, tagId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "删除标签（被流水使用时拒绝）")
    @DeleteMapping("/{tagId}")
    public BusinessResponse<Void> delete(@PathVariable("bookId") Long bookId,
                                         @PathVariable("tagId") Long tagId) {
        tagService.delete(bookId, tagId, CurrentUser.id());
        return BusinessResponse.success(null);
    }
}
