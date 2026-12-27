package xyz.zhangxiuyan.manage.reader.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.entity.SourceExecutionLog;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceLogVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.SourceMetricsVO;
import xyz.zhangxiuyan.manage.reader.mapper.SourceExecutionLogMapper;
import xyz.zhangxiuyan.manage.reader.util.SourceLogSanitizer;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 书源执行诊断日志：脱敏落库、按 owner 隔离查询、7 天清理与管理员聚合指标。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SourceExecutionLogService {

    private final SourceExecutionLogMapper logMapper;
    private final ReaderOnlineProperties properties;

    public void record(Long ownerId, Long sourceId, String operation, long durationMs,
                       Integer httpStatus, String errorMessage, boolean policyBlocked) {
        try {
            SourceExecutionLog entry = new SourceExecutionLog();
            entry.setOwnerId(ownerId);
            entry.setSourceId(sourceId);
            entry.setOperation(operation);
            entry.setDurationMs(durationMs);
            entry.setHttpStatus(httpStatus);
            entry.setErrorMessage(SourceLogSanitizer.sanitizeMessage(errorMessage));
            entry.setPolicyBlocked(policyBlocked ? 1 : 0);
            entry.setCreatedAt(LocalDateTime.now());
            logMapper.insert(entry);
        } catch (Exception e) {
            log.warn("Record source execution log failed: {}", e.getMessage());
        }
    }

    public List<SourceLogVO> listBySource(Long ownerId, Long sourceId, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 500);
        List<SourceExecutionLog> logs = logMapper.selectList(new LambdaQueryWrapper<SourceExecutionLog>()
                .eq(SourceExecutionLog::getOwnerId, ownerId)
                .eq(SourceExecutionLog::getSourceId, sourceId)
                .orderByDesc(SourceExecutionLog::getCreatedAt)
                .last("LIMIT " + safeLimit));
        return logs.stream().map(this::toVO).toList();
    }

    public SourceMetricsVO aggregateMetrics() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(Math.max(1, properties.getSourceLogRetentionDays()));
        List<SourceExecutionLog> logs = logMapper.selectList(new LambdaQueryWrapper<SourceExecutionLog>()
                .ge(SourceExecutionLog::getCreatedAt, cutoff));
        long total = logs.size();
        long failed = 0;
        long blocked = 0;
        Map<String, Long> byOperation = new LinkedHashMap<>();
        for (SourceExecutionLog entry : logs) {
            if (entry.getErrorMessage() != null && !entry.getErrorMessage().isBlank()) {
                failed++;
            }
            if (entry.getPolicyBlocked() != null && entry.getPolicyBlocked() == 1) {
                blocked++;
            }
            String op = entry.getOperation() == null ? "unknown" : entry.getOperation();
            byOperation.merge(op, 1L, Long::sum);
        }
        return new SourceMetricsVO(total, failed, blocked, byOperation);
    }

    /**
     * 清理过期日志，返回删除条数。
     */
    public long cleanupExpired() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(Math.max(1, properties.getSourceLogRetentionDays()));
        return logMapper.delete(new LambdaQueryWrapper<SourceExecutionLog>()
                .lt(SourceExecutionLog::getCreatedAt, cutoff));
    }

    private SourceLogVO toVO(SourceExecutionLog entry) {
        return new SourceLogVO(
                String.valueOf(entry.getId()),
                entry.getSourceId() == null ? null : String.valueOf(entry.getSourceId()),
                entry.getOperation(),
                entry.getDurationMs() == null ? 0 : entry.getDurationMs(),
                entry.getHttpStatus(),
                entry.getErrorMessage(),
                entry.getPolicyBlocked() != null && entry.getPolicyBlocked() == 1,
                entry.getCreatedAt());
    }
}
