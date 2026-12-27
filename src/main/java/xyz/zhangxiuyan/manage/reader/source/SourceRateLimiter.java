package xyz.zhangxiuyan.manage.reader.source;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 出站请求并发与每日配额限制：全局并发 32 / 用户并发 4 / 书源并发 2，
 * 每用户每日请求配额 2000（Redis 计数，Nacos 可配置）。
 */
@Slf4j
@Component
public class SourceRateLimiter {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final StringRedisTemplate redis;
    private final ReaderOnlineProperties properties;
    private final Semaphore globalSemaphore;
    private final ConcurrentHashMap<Long, Semaphore> userSemaphores = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Semaphore> sourceSemaphores = new ConcurrentHashMap<>();

    public SourceRateLimiter(StringRedisTemplate redis, ReaderOnlineProperties properties) {
        this.redis = redis;
        this.properties = properties;
        this.globalSemaphore = new Semaphore(Math.max(1, properties.getGlobalConcurrency()));
    }

    public void acquire(Long ownerId, Long sourceId) {
        long waitMs = 2000;
        boolean globalAcquired = false;
        Semaphore userSemaphore = null;
        Semaphore sourceSemaphore = null;
        try {
            globalAcquired = globalSemaphore.tryAcquire(waitMs, TimeUnit.MILLISECONDS);
            if (!globalAcquired) {
                throw new BusinessException(ReaderErrorCode.SOURCE_BUSY, "global concurrency limit reached");
            }
            if (ownerId != null) {
                userSemaphore = userSemaphores.computeIfAbsent(ownerId,
                        id -> new Semaphore(Math.max(1, properties.getUserConcurrency())));
                if (!userSemaphore.tryAcquire(waitMs, TimeUnit.MILLISECONDS)) {
                    throw new BusinessException(ReaderErrorCode.SOURCE_BUSY, "user concurrency limit reached");
                }
            }
            if (sourceId != null) {
                sourceSemaphore = sourceSemaphores.computeIfAbsent(sourceId,
                        id -> new Semaphore(Math.max(1, properties.getSourceConcurrency())));
                if (!sourceSemaphore.tryAcquire(waitMs, TimeUnit.MILLISECONDS)) {
                    throw new BusinessException(ReaderErrorCode.SOURCE_BUSY, "source concurrency limit reached");
                }
            }
            consumeQuota(ownerId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            releasePermits(globalAcquired, userSemaphore, sourceSemaphore);
            throw new BusinessException(ReaderErrorCode.SOURCE_BUSY, "request interrupted");
        } catch (RuntimeException e) {
            releasePermits(globalAcquired, userSemaphore, sourceSemaphore);
            throw e;
        }
    }

    public void release(Long ownerId, Long sourceId) {
        if (sourceId != null) {
            Semaphore semaphore = sourceSemaphores.get(sourceId);
            if (semaphore != null) {
                semaphore.release();
            }
        }
        if (ownerId != null) {
            Semaphore semaphore = userSemaphores.get(ownerId);
            if (semaphore != null) {
                semaphore.release();
            }
        }
        globalSemaphore.release();
    }

    public <T> T execute(Long ownerId, Long sourceId, Supplier<T> supplier) {
        acquire(ownerId, sourceId);
        try {
            return supplier.get();
        } finally {
            release(ownerId, sourceId);
        }
    }

    /**
     * 消耗一次每日配额；超出时抛出 SOURCE_QUOTA_EXCEEDED。Redis 不可用时放行（记录告警）。
     */
    public void consumeQuota(Long ownerId) {
        if (ownerId == null) {
            return;
        }
        int quota = properties.getDailyRequestQuota();
        if (quota <= 0) {
            return;
        }
        String key = "reader:quota:" + ownerId + ":" + LocalDate.now().format(DAY);
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redis.expire(key, Duration.ofDays(2));
            }
            if (count != null && count > quota) {
                throw new BusinessException(ReaderErrorCode.SOURCE_QUOTA_EXCEEDED, "daily quota exceeded");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Redis quota counter unavailable, allowing request: {}", e.getMessage());
        }
    }

    private void releasePermits(boolean globalAcquired, Semaphore userSemaphore, Semaphore sourceSemaphore) {
        if (sourceSemaphore != null) {
            sourceSemaphore.release();
        }
        if (userSemaphore != null) {
            userSemaphore.release();
        }
        if (globalAcquired) {
            globalSemaphore.release();
        }
    }
}
