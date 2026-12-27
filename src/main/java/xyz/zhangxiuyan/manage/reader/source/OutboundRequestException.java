package xyz.zhangxiuyan.manage.reader.source;

import lombok.Getter;

/**
 * 受控出站请求异常。
 */
@Getter
public class OutboundRequestException extends RuntimeException {

    public enum Kind {
        /** 被出站安全策略拦截（SSRF/协议/端口/allowlist） */
        BLOCKED,
        /** 响应超过大小上限 */
        TOO_LARGE,
        /** 连接/读取/总超时 */
        TIMEOUT,
        /** 网络、DNS、协议错误或重定向次数过多 */
        NETWORK
    }

    private final Kind kind;
    private final Integer httpStatus;

    public OutboundRequestException(Kind kind, String message) {
        this(kind, null, message);
    }

    public OutboundRequestException(Kind kind, Integer httpStatus, String message) {
        super(message);
        this.kind = kind;
        this.httpStatus = httpStatus;
    }

    public OutboundRequestException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.httpStatus = null;
    }
}
