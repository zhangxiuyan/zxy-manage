package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.service.LoginLogService;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("LoginLogStep")
class LoginLogStepTest {

    @Test
    @DisplayName("execute_logsSuccessWithUserAndContext")
    void execute_logsSuccessWithUserAndContext() {
        LoginLogService loginLogService = mock(LoginLogService.class);
        LoginLogStep step = new LoginLogStep(loginLogService);

        LoginUser user = new LoginUser();
        user.setId(5L);
        user.setUsername("bob");
        AuthContext ctx = new AuthContext(user, RequestContext.of("2.2.2.2", "Mozilla"), "PASSWORD");

        boolean cont = step.execute(ctx);

        assertThat(cont).isTrue();
        verify(loginLogService).logSuccess(5L, "bob", "PASSWORD", "2.2.2.2", "Mozilla", "Mozilla");
    }

    @Test
    @DisplayName("order_returns40")
    void order_returns40() {
        assertThat(new LoginLogStep(mock(LoginLogService.class)).order()).isEqualTo(40);
    }
}
