package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.entity.SysUser;
import xyz.zhangxiuyan.manage.service.SysUserService;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("SessionTrackingStep")
class SessionTrackingStepTest {

    @Test
    @DisplayName("execute_updatesLastLoginTimeAndIp")
    void execute_updatesLastLoginTimeAndIp() {
        SysUserService sysUserService = mock(SysUserService.class);
        SessionTrackingStep step = new SessionTrackingStep(sysUserService);

        LoginUser user = new LoginUser();
        user.setId(42L);
        AuthContext ctx = new AuthContext(user, RequestContext.of("9.9.9.9", "ua"), "PASSWORD");

        boolean cont = step.execute(ctx);

        assertThat(cont).isTrue();
        verify(sysUserService).updateById(argThat((SysUser u) ->
                u.getId().equals(42L)
                        && "9.9.9.9".equals(u.getLastLoginIp())
                        && u.getLastLoginTime() != null));
    }

    @Test
    @DisplayName("order_returns30")
    void order_returns30() {
        assertThat(new SessionTrackingStep(mock(SysUserService.class)).order()).isEqualTo(30);
    }
}
