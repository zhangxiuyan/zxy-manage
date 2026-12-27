package xyz.zhangxiuyan.manage.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.constants.FileConstants;
import xyz.zhangxiuyan.manage.entity.SysFile;
import xyz.zhangxiuyan.manage.mapper.SysFileMapper;
import xyz.zhangxiuyan.manage.service.FileService;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 定时清理孤儿文件:status=pending 且创建超过 orphan-days 天的记录。
 */
@Slf4j
@Component
public class FileCleanupTask {

    @Value("${file.cleanup.orphan-days:7}")
    private int orphanDays;

    private final SysFileMapper sysFileMapper;
    private final FileService fileService;

    public FileCleanupTask(SysFileMapper sysFileMapper, FileService fileService) {
        this.sysFileMapper = sysFileMapper;
        this.fileService = fileService;
    }

    @Scheduled(cron = "${file.cleanup.cron:0 0 2 * * ?}")
    public void cleanOrphanFiles() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(orphanDays);
        List<SysFile> orphans = sysFileMapper.selectList(new LambdaQueryWrapper<SysFile>()
                .eq(SysFile::getStatus, FileConstants.STATUS_PENDING)
                .eq(SysFile::getDeleted, 0)
                .lt(SysFile::getCreateTime, threshold));

        if (orphans.isEmpty()) {
            return;
        }
        log.info("Cleaning {} orphan files older than {} days", orphans.size(), orphanDays);

        for (SysFile orphan : orphans) {
            try {
                fileService.delete(orphan.getId(), 0L);
            } catch (Exception e) {
                log.warn("Failed to clean orphan file: id={}", orphan.getId(), e);
            }
        }
    }
}
