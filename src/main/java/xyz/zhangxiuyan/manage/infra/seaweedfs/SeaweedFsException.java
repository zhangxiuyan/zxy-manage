package xyz.zhangxiuyan.manage.infra.seaweedfs;

import lombok.Getter;

/**
 * SeaweedFS 调用异常。携带失败操作类型、路径、HTTP 状态码(若可用),
 * 便于 GlobalExceptionHandler 统一映射为 503 通用错误。
 */
@Getter
public class SeaweedFsException extends RuntimeException {

    private final String operation;
    private final String path;
    private final int httpStatus;

    public SeaweedFsException(String operation, String path, int httpStatus, String message) {
        super(message);
        this.operation = operation;
        this.path = path;
        this.httpStatus = httpStatus;
    }

    public SeaweedFsException(String operation, String path, String message, Throwable cause) {
        super(message, cause);
        this.operation = operation;
        this.path = path;
        this.httpStatus = -1;
    }
}
