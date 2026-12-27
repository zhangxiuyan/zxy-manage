package xyz.zhangxiuyan.manage.book.mapper;

import org.apache.ibatis.annotations.Param;
import xyz.zhangxiuyan.manage.book.entity.vo.AccountDeltaRow;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryAmountRow;
import xyz.zhangxiuyan.manage.book.entity.vo.DailyAmountRow;
import xyz.zhangxiuyan.manage.book.entity.vo.SummaryRow;
import xyz.zhangxiuyan.manage.book.entity.vo.TransferInRow;

import java.time.LocalDate;
import java.util.List;

/**
 * 记账模块聚合查询（自定义 SQL，见 resources/mapper/book/BookReportMapper.xml）。
 */
public interface BookReportMapper {

    /**
     * 各账户的收支净额（不含转入）。
     */
    List<AccountDeltaRow> selectAccountDeltas(@Param("bookId") Long bookId);

    /**
     * 各账户的累计转入金额。
     */
    List<TransferInRow> selectTransferIns(@Param("bookId") Long bookId);

    /**
     * 按日汇总收入/支出，[start, end)。
     */
    List<DailyAmountRow> selectDailyAmounts(@Param("bookId") Long bookId,
                                            @Param("start") LocalDate start,
                                            @Param("end") LocalDate end);

    /**
     * 汇总区间内收入/支出，[start, end)。
     */
    SummaryRow selectSummary(@Param("bookId") Long bookId,
                             @Param("start") LocalDate start,
                             @Param("end") LocalDate end);

    /**
     * 按分类（原始分类，不汇总父级）分组金额，[start, end)。
     */
    List<CategoryAmountRow> selectCategoryAmounts(@Param("bookId") Long bookId,
                                                  @Param("start") LocalDate start,
                                                  @Param("end") LocalDate end,
                                                  @Param("type") String type);

    /**
     * 单日收入/支出汇总。
     */
    SummaryRow selectDayAmount(@Param("bookId") Long bookId,
                               @Param("date") LocalDate date);
}
