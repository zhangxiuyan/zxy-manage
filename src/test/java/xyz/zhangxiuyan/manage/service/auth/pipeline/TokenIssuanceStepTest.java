package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.service.JwtService;
import xyz.zhangxiuyan.manage.service.TokenFamilyService;
import xyz.zhangxiuyan.manage.service.TokenStoreService;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("TokenIssuanceStep")
class TokenIssuanceStepTest {

    private JwtService jwtService;
    private TokenStoreService tokenStoreService;
    private TokenFamilyService tokenFamilyService;
    private TokenIssuanceStep step;

    @BeforeEach
    void setUp() {
        jwtService = mock(JwtService.class);
        tokenStoreService = mock(TokenStoreService.class);
        tokenFamilyService = mock(TokenFamilyService.class);
        step = new TokenIssuanceStep(jwtService, tokenStoreService, tokenFamilyService);
        ReflectionTestUtils.setField(step, "accessTokenExpirationSeconds", 900L);
        ReflectionTestUtils.setField(step, "refreshTokenExpirationSeconds", 604800L);
    }

    @Test
    @DisplayName("execute_generatesAndStoresTokens")
    void execute_generatesAndStoresTokens() {
        LoginUser user = new LoginUser();
        user.setId(7L);
        user.setUsername("alice");
        user.setAuthorities(List.of(new SimpleGrantedAuthority("ROLE_USER")));
        when(jwtService.generateAccessToken(eq("alice"), eq("7"), anyList())).thenReturn("ACCESS");
        when(jwtService.generateRefreshToken()).thenReturn("REFRESH");
        when(tokenFamilyService.createTokenFamily("7")).thenReturn("FAM-1");

        AuthContext ctx = new AuthContext(user, RequestContext.of("1.1.1.1", "ua"), "PASSWORD");
        boolean cont = step.execute(ctx);

        assertThat(cont).isTrue();
        assertThat(ctx.getAccessToken()).isEqualTo("ACCESS");
        assertThat(ctx.getRefreshToken()).isEqualTo("REFRESH");
        assertThat(ctx.getFamilyId()).isEqualTo("FAM-1");
        verify(tokenStoreService).storeRefreshToken(
                eq("REFRESH"), eq("alice"), eq("7"), eq("ua"), eq("1.1.1.1"), eq(604800L), eq("FAM-1"));
    }

    @Test
    @DisplayName("order_returns20")
    void order_returns20() {
        assertThat(step.order()).isEqualTo(20);
    }

    @Test
    @DisplayName("getAccessTokenExpirationSeconds_returnsConfiguredValue")
    void getAccessTokenExpirationSeconds_returnsConfiguredValue() {
        assertThat(step.getAccessTokenExpirationSeconds()).isEqualTo(900L);
    }
}
