package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.service.MfaService;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("MfaGateStep")
class MfaGateStepTest {

    @Test
    @DisplayName("execute_mfaEnabled_setsFlagTrue")
    void execute_mfaEnabled_setsFlagTrue() {
        MfaService mfaService = mock(MfaService.class);
        when(mfaService.isMfaEnabled(1L)).thenReturn(true);
        MfaGateStep step = new MfaGateStep(mfaService);

        LoginUser user = new LoginUser();
        user.setId(1L);
        AuthContext ctx = new AuthContext(user, RequestContext.of("ip", "ua"), "PASSWORD");

        boolean cont = step.execute(ctx);

        assertThat(cont).isTrue();
        assertThat(ctx.isMfaRequired()).isTrue();
    }

    @Test
    @DisplayName("execute_mfaDisabled_setsFlagFalse")
    void execute_mfaDisabled_setsFlagFalse() {
        MfaService mfaService = mock(MfaService.class);
        when(mfaService.isMfaEnabled(1L)).thenReturn(false);
        MfaGateStep step = new MfaGateStep(mfaService);

        LoginUser user = new LoginUser();
        user.setId(1L);
        AuthContext ctx = new AuthContext(user, RequestContext.of("ip", "ua"), "PASSWORD");

        step.execute(ctx);

        assertThat(ctx.isMfaRequired()).isFalse();
    }

    @Test
    @DisplayName("order_returns10")
    void order_returns10() {
        assertThat(new MfaGateStep(mock(MfaService.class)).order()).isEqualTo(10);
    }
}
