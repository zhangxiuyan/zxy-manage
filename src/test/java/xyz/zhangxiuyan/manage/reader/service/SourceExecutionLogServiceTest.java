package xyz.zhangxiuyan.manage.reader.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.entity.SourceExecutionLog;
import xyz.zhangxiuyan.manage.reader.mapper.SourceExecutionLogMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SourceExecutionLogServiceTest {

    @Mock
    private SourceExecutionLogMapper logMapper;

    @Test
    @DisplayName("记录日志时对错误信息脱敏，不落 Cookie/token 明文")
    void recordSanitizesErrorMessage() {
        SourceExecutionLogService service = new SourceExecutionLogService(logMapper, new ReaderOnlineProperties());
        when(logMapper.insert(any(SourceExecutionLog.class))).thenReturn(1);

        service.record(9L, 5L, "search", 120L, 500, "Cookie=secretcookie token=abc123", true);

        ArgumentCaptor<SourceExecutionLog> captor = ArgumentCaptor.forClass(SourceExecutionLog.class);
        verify(logMapper).insert(captor.capture());
        SourceExecutionLog entry = captor.getValue();
        assertThat(entry.getErrorMessage()).doesNotContain("secretcookie").doesNotContain("abc123");
        assertThat(entry.getPolicyBlocked()).isEqualTo(1);
        assertThat(entry.getOwnerId()).isEqualTo(9L);
    }

    @Test
    @DisplayName("清理过期日志返回删除条数")
    void cleanupExpiredLogs() {
        ReaderOnlineProperties props = new ReaderOnlineProperties();
        props.setSourceLogRetentionDays(7);
        SourceExecutionLogService service = new SourceExecutionLogService(logMapper, props);
        when(logMapper.delete(any())).thenReturn(3);

        long deleted = service.cleanupExpired();

        assertThat(deleted).isEqualTo(3L);
        verify(logMapper).delete(any());
    }
}
