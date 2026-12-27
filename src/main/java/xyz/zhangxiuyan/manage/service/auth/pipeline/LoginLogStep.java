package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.service.LoginLogService;

/**
 * 记录成功登录日志。
 */
@Component
@Order(40)
public final class LoginLogStep implements PostAuthStep {

    private final LoginLogService loginLogService;

    public LoginLogStep(LoginLogService loginLogService) {
        this.loginLogService = loginLogService;
    }

    @Override
    public boolean execute(AuthContext context) {
        LoginUser user = context.getUser();
        loginLogService.logSuccess(
                user.getId(),
                user.getUsername(),
                context.getLoginType(),
                context.getRequestContext().ipAddress(),
                context.getRequestContext().userAgent(),
                context.getRequestContext().userAgent()
        );
        return true;
    }

    @Override
    public int order() { return 40; }
}
