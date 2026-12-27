package xyz.zhangxiuyan.manage.infra.seaweedfs;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import xyz.zhangxiuyan.manage.config.SeaweedFsConfig;

import java.io.InputStream;
import java.time.Duration;

/**
 * SeaweedFS Filer HTTP API 封装。所有路径以 / 开头,会拼接到 filerUrl 之后。
 *
 * 重试策略:
 * - 幂等操作(download/delete/exists):连接异常或 5xx 重试 2 次,间隔 200ms
 * - 非幂等操作(upload):不重试(请求体已消费,重试不可靠)
 */
@Slf4j
@Component
@EnableConfigurationProperties(SeaweedFsConfig.class)
public class SeaweedFsClient {

    private static final int MAX_RETRIES = 2;
    private static final long RETRY_INTERVAL_MS = 200L;

    private final RestClient restClient;

    public SeaweedFsClient(SeaweedFsConfig config) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofMillis(config.connectTimeout()).toMillis());
        factory.setReadTimeout((int) Duration.ofMillis(config.readTimeout()).toMillis());
        this.restClient = RestClient.builder()
                .baseUrl(config.filerUrl())
                .requestFactory(factory)
                .build();
    }

    /**
     * 上传文件到指定 Filer 路径。使用 multipart/form-data,Filer 默认接受 "file" 字段。
     */
    public void upload(String path, InputStream stream, long size, String contentType) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", new InputStreamResource(stream) {
            @Override
            public String getFilename() {
                int slash = path.lastIndexOf('/');
                return slash >= 0 ? path.substring(slash + 1) : path;
            }

            @Override
            public long contentLength() {
                return size;
            }
        }).contentType(MediaType.parseMediaType(contentType));

        MultiValueMap<String, HttpEntity<?>> parts = builder.build();
        try {
            restClient.post()
                    .uri(path)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(parts)
                    .retrieve()
                    .toBodilessEntity();
        } catch (ResourceAccessException e) {
            throw new SeaweedFsException("upload", path, "connect failed", e);
        } catch (HttpServerErrorException e) {
            throw new SeaweedFsException("upload", path, e.getStatusCode().value(), "server error");
        } catch (HttpClientErrorException e) {
            throw new SeaweedFsException("upload", path, e.getStatusCode().value(), "client error");
        } catch (RuntimeException e) {
            throw new SeaweedFsException("upload", path, "unexpected", e);
        }
    }

    /**
     * 下载文件,返回响应体输入流。调用方负责关闭流。
     */
    public InputStream download(String path) {
        return withRetry("download", path, () -> {
            try {
                return getStream(path, null);
            } catch (ResourceAccessException e) {
                throw new SeaweedFsException("download", path, "connect failed", e);
            } catch (HttpServerErrorException e) {
                throw new SeaweedFsException("download", path, e.getStatusCode().value(), "server error");
            } catch (HttpClientErrorException e) {
                throw new SeaweedFsException("download", path, e.getStatusCode().value(), "client error");
            } catch (RuntimeException e) {
                throw new SeaweedFsException("download", path, "unexpected", e);
            }
        });
    }

    /**
     * 下载文件指定字节范围。向 Filer 发 Range 头,返回 206 响应的输入流。调用方负责关闭流。
     */
    public InputStream downloadRange(String path, long start, long end) {
        return withRetry("downloadRange", path, () -> {
            try {
                return getStream(path, "bytes=" + start + "-" + end);
            } catch (ResourceAccessException e) {
                throw new SeaweedFsException("downloadRange", path, "connect failed", e);
            } catch (HttpServerErrorException e) {
                throw new SeaweedFsException("downloadRange", path, e.getStatusCode().value(), "server error");
            } catch (HttpClientErrorException e) {
                throw new SeaweedFsException("downloadRange", path, e.getStatusCode().value(), "client error");
            } catch (RuntimeException e) {
                throw new SeaweedFsException("downloadRange", path, "unexpected", e);
            }
        });
    }

    /**
     * 以原始输入流方式读取响应体（不做 HttpMessageConverter 转换）。
     * 使用 exchange(..., false) 保留响应不关闭,流由调用方关闭以释放连接。
     */
    private InputStream getStream(String path, String rangeHeader) {
        return restClient.get()
                .uri(path)
                .headers(headers -> {
                    if (rangeHeader != null) {
                        headers.set("Range", rangeHeader);
                    }
                })
                .exchange((request, response) -> {
                    HttpStatusCode status = response.getStatusCode();
                    if (status.is2xxSuccessful()) {
                        return response.getBody();
                    }
                    String statusText = response.getStatusText();
                    response.close();
                    if (status.is5xxServerError()) {
                        throw new HttpServerErrorException(status, statusText);
                    }
                    throw new HttpClientErrorException(status, statusText);
                }, false);
    }

    /**
     * 删除文件。文件不存在视为成功(幂等)。
     */
    public void delete(String path) {
        withRetry("delete", path, () -> {
            try {
                restClient.delete()
                        .uri(path)
                        .retrieve()
                        .toBodilessEntity();
                return null;
            } catch (ResourceAccessException e) {
                throw new SeaweedFsException("delete", path, "connect failed", e);
            } catch (HttpServerErrorException e) {
                throw new SeaweedFsException("delete", path, e.getStatusCode().value(), "server error");
            } catch (HttpClientErrorException e) {
                HttpStatusCode status = e.getStatusCode();
                if (status == HttpStatusCode.valueOf(404)) {
                    return null;
                }
                throw new SeaweedFsException("delete", path, status.value(), "client error");
            } catch (RuntimeException e) {
                throw new SeaweedFsException("delete", path, "unexpected", e);
            }
        });
    }

    /**
     * 检查文件是否存在。
     */
    public boolean exists(String path) {
        return withRetry("exists", path, () -> {
            try {
                restClient.head()
                        .uri(path)
                        .retrieve()
                        .toBodilessEntity();
                return Boolean.TRUE;
            } catch (ResourceAccessException e) {
                throw new SeaweedFsException("exists", path, "connect failed", e);
            } catch (HttpServerErrorException e) {
                throw new SeaweedFsException("exists", path, e.getStatusCode().value(), "server error");
            } catch (HttpClientErrorException e) {
                HttpStatusCode status = e.getStatusCode();
                if (status == HttpStatusCode.valueOf(404)) {
                    return Boolean.FALSE;
                }
                throw new SeaweedFsException("exists", path, status.value(), "client error");
            } catch (RuntimeException e) {
                throw new SeaweedFsException("exists", path, "unexpected", e);
            }
        });
    }

    /**
     * 对幂等操作执行重试。连接异常或 5xx 重试 MAX_RETRIES 次,4xx 立即抛出。
     */
    private <T> T withRetry(String operation, String path, RetryableAction<T> action) {
        SeaweedFsException last = null;
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            try {
                return action.run();
            } catch (SeaweedFsException e) {
                last = e;
                boolean retryable = isRetryable(e);
                if (!retryable || attempt == MAX_RETRIES) {
                    throw e;
                }
                log.warn("SeaweedFS {} attempt {} failed, path={}, http={}, retrying",
                        operation, attempt + 1, path, e.getHttpStatus(), e);
                sleep(RETRY_INTERVAL_MS);
            }
        }
        throw last;
    }

    private boolean isRetryable(SeaweedFsException e) {
        if (e.getHttpStatus() < 0) {
            return true;
        }
        return e.getHttpStatus() >= 500;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    @FunctionalInterface
    private interface RetryableAction<T> {
        T run();
    }
}
