package xyz.zhangxiuyan.manage.service.auth;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.entity.dto.LoginRequestDTO;
import xyz.zhangxiuyan.manage.entity.vo.LoginResponseVO;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.service.auth.pipeline.SessionIssuer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DisplayName("AuthenticationPipeline")
class AuthenticationPipelineTest {

    private AuthenticationManager authenticationManager;
    private SessionIssuer sessionIssuer;
    private AuthenticationPipeline pipeline;

    @BeforeEach
    void setUp() {
        authenticationManager = mock(AuthenticationManager.class);
        sessionIssuer = mock(SessionIssuer.class);
        pipeline = new AuthenticationPipeline(authenticationManager, sessionIssuer);
    }

    @Test
    @DisplayName("login_success_delegatesToSessionIssuer")
    void login_success_delegatesToSessionIssuer() {
        LoginUser user = new LoginUser();
        user.setId(1L);
        user.setUsername("alice");
        user.setAuthorities(List.of(new SimpleGrantedAuthority("ROLE_USER")));
        Authentication authed = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        when(authenticationManager.authenticate(any())).thenReturn(authed);

        LoginResponseVO vo = LoginResponseVO.builder().accessToken("AT").build();
        when(sessionIssuer.issue(eq(user), any(), eq("PASSWORD"))).thenReturn(vo);

        LoginRequestDTO req = new LoginRequestDTO();
        req.setUserCode("alice");
        req.setPassword("raw");

        LoginResponseVO out = pipeline.login(req, RequestContext.of("1.1.1.1", "ua"));

        assertThat(out.getAccessToken()).isEqualTo("AT");
    }

    @Test
    @DisplayName("login_badCredentials_propagatesBusinessException")
    void login_badCredentials_propagatesBusinessException() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BusinessException("business.auth.wrong.password", "Wrong password"));

        LoginRequestDTO req = new LoginRequestDTO();
        req.setUserCode("alice");
        req.setPassword("wrong");

        assertThatThrownBy(() -> pipeline.login(req, RequestContext.of("1.1.1.1", "ua")))
                .isInstanceOf(BusinessException.class);

        verify(sessionIssuer, never()).issue(any(), any(), any());
    }

    @Test
    @DisplayName("login_disabledAccount_propagatesBusinessException")
    void login_disabledAccount_propagatesBusinessException() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BusinessException("business.user.account.disabled", "Account is disabled"));

        LoginRequestDTO req = new LoginRequestDTO();
        req.setUserCode("alice");
        req.setPassword("raw");

        assertThatThrownBy(() -> pipeline.login(req, RequestContext.of("1.1.1.1", "ua")))
                .isInstanceOf(BusinessException.class);
    }
}
