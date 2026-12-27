package xyz.zhangxiuyan.manage.reader.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.reader.service.SourceExecutionLogService;

/**
 * 定时清理过期的书源执行日志（默认保留 7 天）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SourceLogCleanupTask {

    private final SourceExecutionLogService logService;

    @Scheduled(cron = "${reader.online.log-cleanup-cron:0 30 3 * * ?}")
    public void cleanupExpiredLogs() {
        try {
            long deleted = logService.cleanupExpired();
            if (deleted > 0) {
                log.info("Cleaned {} expired source execution logs", deleted);
            }
        } catch (Exception e) {
            log.warn("Source log cleanup failed: {}", e.getMessage());
        }
    }
}
