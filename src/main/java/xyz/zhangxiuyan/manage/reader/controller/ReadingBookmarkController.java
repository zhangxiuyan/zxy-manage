package xyz.zhangxiuyan.manage.reader.controller;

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
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.reader.entity.dto.BookmarkCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ReadingBookmarkVO;
import xyz.zhangxiuyan.manage.reader.service.ReadingBookmarkService;
import xyz.zhangxiuyan.manage.reader.util.CurrentUser;

import java.util.List;

@Tag(name = "阅读-书签")
@RestController
@RequestMapping("/reader/books")
@RequiredArgsConstructor
public class ReadingBookmarkController {

    private final ReadingBookmarkService bookmarkService;

    @Operation(summary = "查询书籍书签")
    @GetMapping("/{bookId}/bookmarks")
    public BusinessResponse<List<ReadingBookmarkVO>> list(@PathVariable Long bookId) {
        return BusinessResponse.success(bookmarkService.list(bookId, CurrentUser.id()));
    }

    @Operation(summary = "创建书签")
    @PostMapping("/{bookId}/bookmarks")
    public BusinessResponse<ReadingBookmarkVO> create(@PathVariable Long bookId,
                                                      @Valid @RequestBody BookmarkCreateDTO dto) {
        return BusinessResponse.success(bookmarkService.create(bookId, CurrentUser.id(), dto));
    }

    @Operation(summary = "删除书签（软删）")
    @DeleteMapping("/{bookId}/bookmarks/{bookmarkId}")
    public BusinessResponse<Void> delete(@PathVariable Long bookId, @PathVariable Long bookmarkId) {
        bookmarkService.delete(bookId, bookmarkId, CurrentUser.id());
        return BusinessResponse.success(null);
    }
}
