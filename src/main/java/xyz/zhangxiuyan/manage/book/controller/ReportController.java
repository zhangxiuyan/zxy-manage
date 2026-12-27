package xyz.zhangxiuyan.manage.book.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.CompareReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.MonthlyReportVO;
import xyz.zhangxiuyan.manage.book.service.ReportService;
import xyz.zhangxiuyan.manage.book.util.CurrentUser;
import xyz.zhangxiuyan.manage.http.BusinessResponse;

import java.util.List;

@Tag(name = "记账-报表")
@RestController
@RequestMapping("/book/books/{bookId}/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @Operation(summary = "月度摘要 + 每日收支趋势")
    @GetMapping("/monthly")
    public BusinessResponse<MonthlyReportVO> monthly(@PathVariable("bookId") Long bookId,
                                                     @RequestParam("month") String month) {
        return BusinessResponse.success(reportService.monthly(bookId, month, CurrentUser.id()));
    }

    @Operation(summary = "分类占比（一级分类汇总，type 默认 expense）")
    @GetMapping("/category")
    public BusinessResponse<List<CategoryReportVO>> category(@PathVariable("bookId") Long bookId,
                                                             @RequestParam("month") String month,
                                                             @RequestParam(value = "type", required = false) String type) {
        return BusinessResponse.success(reportService.category(bookId, month, type, CurrentUser.id()));
    }

    @Operation(summary = "单日同期对比（本月第 D 天 vs 上月同日，上月不足截断）")
    @GetMapping("/compare")
    public BusinessResponse<CompareReportVO> compare(@PathVariable("bookId") Long bookId,
                                                     @RequestParam("month") String month,
                                                     @RequestParam(value = "day", required = false) Integer day) {
        return BusinessResponse.success(reportService.compare(bookId, month, day, CurrentUser.id()));
    }
}
