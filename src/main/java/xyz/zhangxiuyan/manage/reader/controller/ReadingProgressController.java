package xyz.zhangxiuyan.manage.reader.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.reader.entity.dto.ProgressSaveDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ProgressSaveVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ReadingProgressVO;
import xyz.zhangxiuyan.manage.reader.service.ReadingProgressService;
import xyz.zhangxiuyan.manage.reader.util.CurrentUser;

@Tag(name = "阅读-进度")
@RestController
@RequestMapping("/reader/books")
@RequiredArgsConstructor
public class ReadingProgressController {

    private final ReadingProgressService progressService;

    @Operation(summary = "获取阅读进度")
    @GetMapping("/{bookId}/progress")
    public BusinessResponse<ReadingProgressVO> get(@PathVariable Long bookId) {
        return BusinessResponse.success(progressService.get(bookId, CurrentUser.id()));
    }

    @Operation(summary = "保存阅读进度（版本冲突返回 accepted=false 与服务端进度）")
    @PutMapping("/{bookId}/progress")
    public BusinessResponse<ProgressSaveVO> save(@PathVariable Long bookId,
                                                 @Valid @RequestBody ProgressSaveDTO dto) {
        return BusinessResponse.success(progressService.save(bookId, CurrentUser.id(), dto));
    }
}
