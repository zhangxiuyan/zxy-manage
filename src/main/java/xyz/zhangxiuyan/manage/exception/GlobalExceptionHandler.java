package xyz.zhangxiuyan.manage.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.MessageSource;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import xyz.zhangxiuyan.manage.http.BaseResponse;
import xyz.zhangxiuyan.manage.http.BusinessResponse;
import xyz.zhangxiuyan.manage.infra.seaweedfs.SeaweedFsException;

import jakarta.annotation.Resource;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @Resource
    private MessageSource messageSource;

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public BusinessResponse<Void> handleValidationException(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(this::getLocalizedMessage)
                .collect(Collectors.joining("; "));
        log.warn("Validation failed: {}", message);
        return BusinessResponse.error(message);
    }

    @ExceptionHandler(BusinessException.class)
    public BusinessResponse<Void> handleBusinessException(BusinessException ex) {
        // 约定：messageKey 为 i18n 消息 key，找不到时回退为默认消息
        String message = getLocalizedMessage(ex.getMessageKey(), ex.getMessage());
        int code = ex.getCode() != null ? ex.getCode() : BaseResponse.DEFAULT_ERROR_CODE;
        log.warn("Business error: code={}, message={}", code, message);
        return BusinessResponse.error(code, message);
    }

    @ExceptionHandler(AccountLockoutException.class)
    public BusinessResponse<Void> handleAccountLockoutException(AccountLockoutException ex) {
        log.warn("Account locked: {}", ex.getMessage());
        return BusinessResponse.error(ex.getMessage());
    }

    @ExceptionHandler(RateLimitException.class)
    public BusinessResponse<Void> handleRateLimitException(RateLimitException ex) {
        log.warn("Rate limited: {}", ex.getMessage());
        return BusinessResponse.error(ex.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public BusinessResponse<Void> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex) {
        log.warn("Upload size exceeded: {}", ex.getMessage());
        String message = getLocalizedMessage("business.file.size.exceeded", "文件大小超过限制");
        return BusinessResponse.error(message);
    }

    @ExceptionHandler(SeaweedFsException.class)
    public BusinessResponse<Void> handleSeaweedFsException(SeaweedFsException ex) {
        log.error("SeaweedFS storage error: op={}, path={}, http={}",
                ex.getOperation(), ex.getPath(), ex.getHttpStatus(), ex);
        String message = getLocalizedMessage("business.file.storage.error", "文件存储服务暂时不可用");
        return BusinessResponse.error(message);
    }

    @ExceptionHandler(Exception.class)
    public BusinessResponse<Void> handleException(Exception ex) {
        log.error("Unexpected error", ex);
        return BusinessResponse.error("Internal server error");
    }

    private String getLocalizedMessage(FieldError error) {
        String code = error.getDefaultMessage();
        if (code != null) {
            // Strip {} if message code is wrapped like {business.user.userCode.required}
            if (code.startsWith("{") && code.endsWith("}")) {
                code = code.substring(1, code.length() - 1);
            }
            try {
                return messageSource.getMessage(code, error.getArguments(), LocaleContextHolder.getLocale());
            } catch (Exception e) {
                // Fallback to default message
            }
        }
        return error.getDefaultMessage() != null ? error.getDefaultMessage() : "Validation error";
    }

    private String getLocalizedMessage(String code, String defaultMessage) {
        try {
            return messageSource.getMessage(code, null, LocaleContextHolder.getLocale());
        } catch (Exception e) {
            return defaultMessage;
        }
    }
}
