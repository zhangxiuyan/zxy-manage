package xyz.zhangxiuyan.manage.reader.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 书源与在线阅读配置（Nacos 可覆盖，前缀 reader.online）。
 * 默认值与 openspec 决策一致：源并发 2 / 用户并发 4 / 全局 32，搜索 deadline 10s，
 * 请求超时 5s/10s/15s，响应上限 HTML 3MB / JSON 1MB，每日配额 2000，每用户书源上限 200 等。
 */
@Data
@Component
@ConfigurationProperties(prefix = "reader.online")
public class ReaderOnlineProperties {

    /** 允许的出站端口（非 80/443 需加入允许列表或 host+port allowlist） */
    private List<Integer> allowedPorts = new ArrayList<>(List.of(80, 443));

    /** 全局私网放行 host:port 精确 allowlist（管理员在 Nacos 维护） */
    private List<String> privateAllowlist = new ArrayList<>();

    private int maxRedirects = 5;
    private int connectTimeoutMs = 5000;
    private int readTimeoutMs = 10000;
    private int requestTimeoutMs = 15000;
    private int searchDeadlineMs = 10000;

    private int maxHtmlBytes = 3 * 1024 * 1024;
    private int maxJsonBytes = 1024 * 1024;
    private int maxImageBytes = 5 * 1024 * 1024;

    private int maxSourcesPerUser = 200;
    private int dailyRequestQuota = 2000;
    private int userConcurrency = 4;
    private int sourceConcurrency = 2;
    private int globalConcurrency = 32;

    private int searchMaxPerSource = 20;
    private int searchMaxTotal = 100;
    private int searchThreadPoolSize = 16;

    private int chapterCacheTtlHours = 24;
    private int metaCacheTtlHours = 6;
    private int chapterCacheMaxBytes = 2 * 1024 * 1024;

    private int importMaxSources = 500;
    private int importMaxBytes = 5 * 1024 * 1024;

    private int sourceLogRetentionDays = 7;

    private int imageCacheTtlMinutes = 30;
    private int imageCacheMaxEntries = 128;

    private double changeSourceHighConfidence = 0.75;
    private int changeSourceCandidateLimit = 5;
}
