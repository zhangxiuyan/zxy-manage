package xyz.zhangxiuyan.manage.reader.controller;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceExportDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceImportDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceTestDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.SourceUpdateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceImportResultVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceLogVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceMetricsVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceTestVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceVO;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.service.BookSourceService;
import xyz.zhangxiuyan.manage.reader.service.SourceExecutionLogService;
import xyz.zhangxiuyan.manage.reader.util.CurrentUser;

import java.util.List;

@Tag(name = "阅读-书源")
@RestController
@RequestMapping("/reader/sources")
@RequiredArgsConstructor
public class ReaderSourceController {

    private final BookSourceService sourceService;
    private final SourceExecutionLogService logService;

    @Operation(summary = "我的书源列表")
    @GetMapping
    public BusinessResponse<List<SourceVO>> list() {
        return BusinessResponse.success(sourceService.list(CurrentUser.id()));
    }

    @Operation(summary = "创建书源（rawJson）")
    @PostMapping
    public BusinessResponse<SourceVO> create(@Valid @RequestBody SourceCreateDTO dto) {
        return BusinessResponse.success(sourceService.create(CurrentUser.id(), dto));
    }

    @Operation(summary = "书源详情")
    @GetMapping("/{sourceId}")
    public BusinessResponse<SourceVO> get(@PathVariable Long sourceId) {
        return BusinessResponse.success(sourceService.get(CurrentUser.id(), sourceId));
    }

    @Operation(summary = "更新书源（编辑 rawJson / 分组 / 优先级 / 启停）")
    @PutMapping("/{sourceId}")
    public BusinessResponse<SourceVO> update(@PathVariable Long sourceId,
                                             @Valid @RequestBody SourceUpdateDTO dto) {
        return BusinessResponse.success(sourceService.update(CurrentUser.id(), sourceId, dto));
    }

    @Operation(summary = "删除书源（被引用时拒绝）")
    @DeleteMapping("/{sourceId}")
    public BusinessResponse<Void> delete(@PathVariable Long sourceId) {
        sourceService.delete(CurrentUser.id(), sourceId);
        return BusinessResponse.success(null);
    }

    @Operation(summary = "导入 Legado 书源（单对象或数组，按 bookSourceUrl 判重）")
    @PostMapping("/import")
    public BusinessResponse<SourceImportResultVO> importSources(@Valid @RequestBody SourceImportDTO dto) {
        return BusinessResponse.success(sourceService.importSources(CurrentUser.id(), dto));
    }

    @Operation(summary = "批量导出自己的书源（Legado 兼容 JSON 数组）")
    @PostMapping("/export")
    public BusinessResponse<List<JsonNode>> exportSources(@Valid @RequestBody SourceExportDTO dto) {
        return BusinessResponse.success(sourceService.exportSources(CurrentUser.id(), dto.ids()));
    }

    @Operation(summary = "导出单个书源")
    @GetMapping("/{sourceId}/export")
    public BusinessResponse<JsonNode> exportSource(@PathVariable Long sourceId) {
        return BusinessResponse.success(sourceService.exportSource(CurrentUser.id(), sourceId));
    }

    @Operation(summary = "书源测试控制台（search/detail/toc/content）")
    @PostMapping("/{sourceId}/test")
    public BusinessResponse<SourceTestVO> test(@PathVariable Long sourceId,
                                               @Valid @RequestBody SourceTestDTO dto) {
        return BusinessResponse.success(sourceService.test(CurrentUser.id(), sourceId, dto));
    }

    @Operation(summary = "查看自己的书源执行日志（脱敏）")
    @GetMapping("/{sourceId}/logs")
    public BusinessResponse<List<SourceLogVO>> logs(@PathVariable Long sourceId,
                                                    @RequestParam(defaultValue = "100") int limit) {
        Long ownerId = CurrentUser.id();
        sourceService.requireOwnedSource(ownerId, sourceId);
        return BusinessResponse.success(logService.listBySource(ownerId, sourceId, limit));
    }

    @Operation(summary = "管理员查看脱敏聚合指标")
    @GetMapping("/metrics/aggregate")
    public BusinessResponse<SourceMetricsVO> aggregateMetrics() {
        requireAdmin();
        return BusinessResponse.success(logService.aggregateMetrics());
    }

    private void requireAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority() != null
                        && a.getAuthority().toUpperCase().contains("ADMIN"));
        if (!admin) {
            throw new BusinessException(ReaderErrorCode.SOURCE_ADMIN_REQUIRED);
        }
    }
}
