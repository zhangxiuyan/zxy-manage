package xyz.zhangxiuyan.manage.book.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.book.entity.dto.TransactionQueryDTO;
import xyz.zhangxiuyan.manage.book.entity.dto.TransactionSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.TransactionVO;
import xyz.zhangxiuyan.manage.book.service.TransactionService;
import xyz.zhangxiuyan.manage.book.util.CurrentUser;
import xyz.zhangxiuyan.manage.http.BusinessResponse;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Tag(name = "记账-流水")
@RestController
@RequestMapping("/book/books/{bookId}/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    @Operation(summary = "分页查询流水（按月/日期区间/类型/账户/分类/标签/关键词）")
    @GetMapping
    public BusinessResponse<IPage<TransactionVO>> page(@PathVariable("bookId") Long bookId,
                                                       TransactionQueryDTO query) {
        return BusinessResponse.success(transactionService.page(bookId, query, CurrentUser.id()));
    }

    @Operation(summary = "流水详情")
    @GetMapping("/{transactionId}")
    public BusinessResponse<TransactionVO> get(@PathVariable("bookId") Long bookId,
                                               @PathVariable("transactionId") Long transactionId) {
        return BusinessResponse.success(transactionService.get(bookId, transactionId, CurrentUser.id()));
    }

    @Operation(summary = "创建流水")
    @PostMapping
    public BusinessResponse<Void> create(@PathVariable("bookId") Long bookId,
                                         @Valid @RequestBody TransactionSaveDTO dto) {
        transactionService.create(bookId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "更新流水")
    @PutMapping("/{transactionId}")
    public BusinessResponse<Void> update(@PathVariable("bookId") Long bookId,
                                         @PathVariable("transactionId") Long transactionId,
                                         @Valid @RequestBody TransactionSaveDTO dto) {
        transactionService.update(bookId, transactionId, dto, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "删除流水（软删）")
    @DeleteMapping("/{transactionId}")
    public BusinessResponse<Void> delete(@PathVariable("bookId") Long bookId,
                                         @PathVariable("transactionId") Long transactionId) {
        transactionService.delete(bookId, transactionId, CurrentUser.id());
        return BusinessResponse.success(null);
    }

    @Operation(summary = "导出 CSV（筛选条件与列表一致，UTF-8 带 BOM）")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@PathVariable("bookId") Long bookId,
                                         TransactionQueryDTO query) {
        byte[] csv = transactionService.exportCsv(bookId, query, CurrentUser.id());
        String filename = "transactions-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv);
    }
}
