package xyz.zhangxiuyan.manage.http;

import lombok.Getter;

@Getter
public class BusinessResponse<T> extends BaseResponse {

    private final T data;

    private BusinessResponse(boolean success, String message, int code, T data) {
        super(success, message, code);
        this.data = data;
    }

    public static <T> BusinessResponse<T> success(T data) {
        return new BusinessResponse<>(true, null, BaseResponse.DEFAULT_SUCCESS_CODE, data);
    }

    public static <T> BusinessResponse<T> success(String message, T data) {
        return new BusinessResponse<>(true, message, BaseResponse.DEFAULT_SUCCESS_CODE, data);
    }

    public static <T> BusinessResponse<T> error(String message) {
        return new BusinessResponse<>(false, message, BaseResponse.DEFAULT_ERROR_CODE, null);
    }

    public static <T> BusinessResponse<T> error(int code, String message) {
        return new BusinessResponse<>(false, message, code, null);
    }
}