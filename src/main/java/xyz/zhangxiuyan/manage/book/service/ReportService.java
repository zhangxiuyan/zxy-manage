package xyz.zhangxiuyan.manage.book.service;

import xyz.zhangxiuyan.manage.book.entity.vo.CategoryReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.CompareReportVO;
import xyz.zhangxiuyan.manage.book.entity.vo.MonthlyReportVO;

import java.util.List;

public interface ReportService {

    /**
     * 月度摘要 + 每日收支趋势。
     */
    MonthlyReportVO monthly(Long bookId, String month, Long userId);

    /**
     * 分类占比（一级分类汇总），type 默认 expense。
     */
    List<CategoryReportVO> category(Long bookId, String month, String type, Long userId);

    /**
     * 单日同期对比：本月第 D 天 vs 上月第 min(D, 上月天数) 天。
     */
    CompareReportVO compare(Long bookId, String month, Integer day, Long userId);
}
