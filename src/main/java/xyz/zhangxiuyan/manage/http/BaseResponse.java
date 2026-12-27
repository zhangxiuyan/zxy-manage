package xyz.zhangxiuyan.manage.http;

import lombok.Getter;

@Getter
public class BaseResponse {

    /**
     * 未指定错误码时使用的默认值。
     */
    public static final int DEFAULT_ERROR_CODE = 500;

    /**
     * 未指定成功码时使用的默认值。
     */
    public static final int DEFAULT_SUCCESS_CODE = 200;

    private final boolean success;
    private final String message;
    private final int code;

    protected BaseResponse(boolean success, String message, int code) {
        this.success = success;
        this.message = message;
        this.code = code;
    }

    public static BaseResponse success() {
        return new BaseResponse(true, null, DEFAULT_SUCCESS_CODE);
    }
}