package xyz.zhangxiuyan.manage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * SeaweedFS 连接配置。对应 application.yml 中 {@code file.storage.seaweedfs.*}。
 */
@ConfigurationProperties(prefix = "file.storage.seaweedfs")
public record SeaweedFsConfig(
        String filerUrl,
        int connectTimeout,
        int readTimeout
) {
}
