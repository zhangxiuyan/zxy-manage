package xyz.zhangxiuyan.manage.exception;

import lombok.Getter;

public class BusinessException extends RuntimeException {

    /**
     * 数字错误码；未指定时为 null，由 GlobalExceptionHandler 回落为默认错误码。
     */
    @Getter
    private final Integer code;

    /**
     * i18n 消息 key，由 GlobalExceptionHandler 本地化。
     */
    @Getter
    private final String messageKey;

    private final String message;

    public BusinessException(String messageKey) {
        super(messageKey);
        this.code = null;
        this.messageKey = messageKey;
        this.message = messageKey;
    }

    public BusinessException(String messageKey, String defaultMessage) {
        super(defaultMessage);
        this.code = null;
        this.messageKey = messageKey;
        this.message = defaultMessage;
    }

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
        this.messageKey = errorCode.getMessage();
        this.message = errorCode.getMessage();
    }

    /**
     * 携带错误码与诊断细节（message 用于日志/诊断；对客户端仍按 messageKey 本地化）。
     */
    public BusinessException(ErrorCode errorCode, String detailMessage) {
        super(detailMessage);
        this.code = errorCode.getCode();
        this.messageKey = errorCode.getMessage();
        this.message = detailMessage;
    }

    @Override
    public String getMessage() {
        return message;
    }
}
