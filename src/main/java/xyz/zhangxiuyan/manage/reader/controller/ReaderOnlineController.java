package xyz.zhangxiuyan.manage.reader.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.reader.entity.dto.ChangeSourceApplyDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.ChangeSourceMatchDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.OnlineBookCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ChangeSourceMatchVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ChapterContentVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.OnlineBookVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.OnlineTocVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SearchResponseVO;
import xyz.zhangxiuyan.manage.reader.service.OnlineBookService;
import xyz.zhangxiuyan.manage.reader.service.OnlineSearchService;
import xyz.zhangxiuyan.manage.reader.util.CurrentUser;

@Tag(name = "阅读-在线书与搜索")
@RestController
@RequestMapping("/reader")
@RequiredArgsConstructor
public class ReaderOnlineController {

    private final OnlineSearchService searchService;
    private final OnlineBookService onlineBookService;

    @Operation(summary = "多源搜索（无状态、部分结果、每源 20 / 全局 100 截断）")
    @GetMapping("/search")
    public BusinessResponse<SearchResponseVO> search(@RequestParam("keyword") String keyword) {
        return BusinessResponse.success(searchService.search(CurrentUser.id(), keyword));
    }

    @Operation(summary = "将搜索结果加入书架")
    @PostMapping("/online/books")
    public BusinessResponse<OnlineBookVO> addToShelf(@Valid @RequestBody OnlineBookCreateDTO dto) {
        return BusinessResponse.success(onlineBookService.addToShelf(CurrentUser.id(), dto));
    }

    @Operation(summary = "在线书详情（当前选中映射）")
    @GetMapping("/books/{bookId}/online")
    public BusinessResponse<OnlineBookVO> detail(@PathVariable Long bookId) {
        return BusinessResponse.success(onlineBookService.detail(CurrentUser.id(), bookId));
    }

    @Operation(summary = "获取已落库的在线目录")
    @GetMapping("/books/{bookId}/online/toc")
    public BusinessResponse<OnlineTocVO> toc(@PathVariable Long bookId) {
        return BusinessResponse.success(onlineBookService.getToc(CurrentUser.id(), bookId));
    }

    @Operation(summary = "刷新在线目录（按 chapterUrl upsert，保持章节 ID 稳定）")
    @PostMapping("/books/{bookId}/online/toc/refresh")
    public BusinessResponse<OnlineTocVO> refreshToc(@PathVariable Long bookId) {
        return BusinessResponse.success(onlineBookService.refreshToc(CurrentUser.id(), bookId));
    }

    @Operation(summary = "获取章节正文（经清洗；支持 refresh=true 强制刷新缓存）")
    @GetMapping("/books/{bookId}/chapters/{chapterId}/content")
    public BusinessResponse<ChapterContentVO> chapterContent(
            @PathVariable Long bookId,
            @PathVariable Long chapterId,
            @RequestParam(value = "refresh", defaultValue = "false") boolean refresh) {
        return BusinessResponse.success(onlineBookService.chapterContent(CurrentUser.id(), bookId, chapterId, refresh));
    }

    @Operation(summary = "换源：搜索用户启用书源")
    @GetMapping("/books/{bookId}/online/change-source/search")
    public BusinessResponse<SearchResponseVO> changeSourceSearch(
            @PathVariable Long bookId,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return BusinessResponse.success(onlineBookService.changeSourceSearch(CurrentUser.id(), bookId, keyword));
    }

    @Operation(summary = "换源：创建/复用映射、拉目录并计算章节匹配")
    @PostMapping("/books/{bookId}/online/change-source/match")
    public BusinessResponse<ChangeSourceMatchVO> changeSourceMatch(
            @PathVariable Long bookId,
            @Valid @RequestBody ChangeSourceMatchDTO dto) {
        return BusinessResponse.success(onlineBookService.matchChangeSource(CurrentUser.id(), bookId, dto));
    }

    @Operation(summary = "换源：低置信度确认后切换到目标映射与章节")
    @PostMapping("/books/{bookId}/online/change-source/apply")
    public BusinessResponse<ChangeSourceMatchVO> changeSourceApply(
            @PathVariable Long bookId,
            @Valid @RequestBody ChangeSourceApplyDTO dto) {
        return BusinessResponse.success(onlineBookService.applyChangeSource(CurrentUser.id(), bookId, dto));
    }
}
