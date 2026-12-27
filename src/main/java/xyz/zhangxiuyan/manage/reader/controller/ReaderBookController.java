package xyz.zhangxiuyan.manage.reader.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.web.multipart.MultipartFile;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.reader.entity.dto.LibraryBookQueryDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.LibraryBookUpdateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.LibraryBookVO;
import xyz.zhangxiuyan.manage.reader.service.LibraryBookService;
import xyz.zhangxiuyan.manage.reader.util.CurrentUser;

@Tag(name = "阅读-书籍")
@RestController
@RequestMapping("/reader/books")
@RequiredArgsConstructor
public class ReaderBookController {

    private final LibraryBookService libraryBookService;

    @Operation(summary = "上传本地书籍（EPUB/PDF/TXT/DOCX/Markdown）")
    @PostMapping
    public BusinessResponse<LibraryBookVO> upload(@RequestParam("file") MultipartFile file) {
        return BusinessResponse.success(libraryBookService.upload(file, CurrentUser.id()));
    }

    @Operation(summary = "分页查询我的书架")
    @GetMapping
    public BusinessResponse<IPage<LibraryBookVO>> page(LibraryBookQueryDTO query) {
        return BusinessResponse.success(libraryBookService.page(CurrentUser.id(), query));
    }

    @Operation(summary = "书籍详情")
    @GetMapping("/{bookId}")
    public BusinessResponse<LibraryBookVO> get(@PathVariable Long bookId) {
        return BusinessResponse.success(libraryBookService.get(bookId, CurrentUser.id()));
    }

    @Operation(summary = "编辑书籍元数据（书名/作者）")
    @PutMapping("/{bookId}")
    public BusinessResponse<LibraryBookVO> update(@PathVariable Long bookId,
                                                  @Valid @RequestBody LibraryBookUpdateDTO dto) {
        return BusinessResponse.success(libraryBookService.update(bookId, dto, CurrentUser.id()));
    }

    @Operation(summary = "删除书籍（同步删除全部资产后软删记录）")
    @DeleteMapping("/{bookId}")
    public BusinessResponse<Void> delete(@PathVariable Long bookId) {
        libraryBookService.delete(bookId, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "获取书籍原件内容（支持 HTTP Range）")
    @GetMapping("/{bookId}/content")
    public void content(@PathVariable Long bookId, HttpServletRequest request, HttpServletResponse response) {
        libraryBookService.streamContent(bookId, CurrentUser.id(),
                request.getHeader("Range"),
                request.getHeader("If-Range"),
                request.getHeader("If-None-Match"),
                response);
    }

    @Operation(summary = "获取书籍封面")
    @GetMapping("/{bookId}/cover")
    public void cover(@PathVariable Long bookId, HttpServletResponse response) {
        libraryBookService.streamCover(bookId, CurrentUser.id(), response);
    }
}
