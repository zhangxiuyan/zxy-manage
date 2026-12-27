package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.entity.vo.LoginResponseVO;
import xyz.zhangxiuyan.manage.service.JwtService;
import xyz.zhangxiuyan.manage.service.MfaService;
import xyz.zhangxiuyan.manage.service.TokenFamilyService;
import xyz.zhangxiuyan.manage.service.TokenStoreService;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DisplayName("SessionIssuer")
class SessionIssuerTest {

    @Test
    @DisplayName("issue_runsStepsInOrder_buildsResponse")
    void issue_runsStepsInOrder_buildsResponse() {
        MfaService mfaService = mock(MfaService.class);
        when(mfaService.isMfaEnabled(1L)).thenReturn(true);

        JwtService jwtService = mock(JwtService.class);
        TokenStoreService tokenStoreService = mock(TokenStoreService.class);
        TokenFamilyService tokenFamilyService = mock(TokenFamilyService.class);
        when(jwtService.generateAccessToken(any(), any(), anyList())).thenReturn("AT");
        when(jwtService.generateRefreshToken()).thenReturn("RT");
        when(tokenFamilyService.createTokenFamily(any())).thenReturn("FAM");

        MfaGateStep mfa = new MfaGateStep(mfaService);
        TokenIssuanceStep issuance = new TokenIssuanceStep(jwtService, tokenStoreService, tokenFamilyService);
        ReflectionTestUtils.setField(issuance, "accessTokenExpirationSeconds", 900L);
        ReflectionTestUtils.setField(issuance, "refreshTokenExpirationSeconds", 604800L);

        SessionIssuer issuer = new SessionIssuer(List.of(mfa, issuance), issuance);

        LoginUser user = new LoginUser();
        user.setId(1L);
        user.setUsername("alice");
        user.setAuthorities(List.of(new SimpleGrantedAuthority("ROLE_USER")));

        LoginResponseVO vo = issuer.issue(user, RequestContext.of("1.1.1.1", "ua"), "PASSWORD");

        assertThat(vo.getAccessToken()).isEqualTo("AT");
        assertThat(vo.getRefreshToken()).isEqualTo("RT");
        assertThat(vo.getTokenType()).isEqualTo("Bearer");
        assertThat(vo.getExpiresIn()).isEqualTo(900L);
        assertThat(vo.getMfaRequired()).isTrue();
    }
}
