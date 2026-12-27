package xyz.zhangxiuyan.manage.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.entity.SysFileDownloadLog;
import xyz.zhangxiuyan.manage.mapper.SysFileDownloadLogMapper;

/**
 * 异步下载审计日志写入器。失败仅记录日志,不影响主流程。
 */
@Slf4j
@Component
public class AsyncDownloadLogger {

    private final SysFileDownloadLogMapper downloadLogMapper;

    public AsyncDownloadLogger(SysFileDownloadLogMapper downloadLogMapper) {
        this.downloadLogMapper = downloadLogMapper;
    }

    @Async
    public void log(Long fileId, String fileName, String md5, Long userId, String ip, String ua) {
        try {
            SysFileDownloadLog record = new SysFileDownloadLog();
            record.setFileId(fileId);
            record.setFileName(fileName);
            record.setFileMd5(md5);
            record.setDownloadUserId(userId);
            record.setDownloadIp(ip);
            record.setUserAgent(ua);
            record.setDeleted(0);
            downloadLogMapper.insert(record);
        } catch (Exception e) {
            log.warn("Failed to write download log: fileId={}, userId={}", fileId, userId, e);
        }
    }
}
