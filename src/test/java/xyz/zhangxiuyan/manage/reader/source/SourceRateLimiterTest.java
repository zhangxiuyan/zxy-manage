package xyz.zhangxiuyan.manage.reader.source;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SourceRateLimiterTest {

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOps;

    private ReaderOnlineProperties props;
    private SourceRateLimiter limiter;

    @BeforeEach
    void setUp() {
        props = new ReaderOnlineProperties();
        props.setUserConcurrency(1);
        props.setSourceConcurrency(1);
        props.setGlobalConcurrency(2);
        limiter = new SourceRateLimiter(redis, props);
    }

    @Test
    @DisplayName("每日配额超限时抛出 SOURCE_QUOTA_EXCEEDED")
    void rejectsWhenDailyQuotaExceeded() {
        when(redis.opsForValue()).thenReturn(valueOps);
        props.setDailyRequestQuota(2000);
        when(valueOps.increment(anyString())).thenReturn(2001L);

        assertThatThrownBy(() -> limiter.consumeQuota(9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.SOURCE_QUOTA_EXCEEDED.getCode()));
    }

    @Test
    @DisplayName("首次计数设置过期时间；获取/释放并发许可后可再次获取")
    void acquireReleaseSemaphoresAndQuotaExpiry() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(anyString())).thenReturn(1L, 2L);

        limiter.acquire(9L, 5L);
        limiter.release(9L, 5L);
        limiter.acquire(9L, 5L);
        limiter.release(9L, 5L);

        verify(valueOps, atLeastOnce()).increment(anyString());
        verify(redis).expire(anyString(), any(Duration.class));
    }
}
