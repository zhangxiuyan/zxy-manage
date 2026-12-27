package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.entity.SysUser;
import xyz.zhangxiuyan.manage.service.SysUserService;

import java.time.LocalDateTime;

/**
 * 更新 SysUser 的最后登录时间与 IP。
 */
@Component
@Order(30)
public final class SessionTrackingStep implements PostAuthStep {

    private final SysUserService sysUserService;

    public SessionTrackingStep(SysUserService sysUserService) {
        this.sysUserService = sysUserService;
    }

    @Override
    public boolean execute(AuthContext context) {
        SysUser update = new SysUser();
        update.setId(context.getUser().getId());
        update.setLastLoginTime(LocalDateTime.now());
        update.setLastLoginIp(context.getRequestContext().ipAddress());
        sysUserService.updateById(update);
        return true;
    }

    @Override
    public int order() { return 30; }
}
