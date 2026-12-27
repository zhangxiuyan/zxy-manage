package xyz.zhangxiuyan.manage.service.auth.provider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import xyz.zhangxiuyan.manage.config.RsaKeyManager;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.entity.SysRole;
import xyz.zhangxiuyan.manage.entity.SysUser;
import xyz.zhangxiuyan.manage.entity.dto.LoginRequestDTO;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.mapper.SysRoleMapper;
import xyz.zhangxiuyan.manage.service.AttackPreventionService;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;
import xyz.zhangxiuyan.manage.service.auth.resolver.PrincipalResolver;
import xyz.zhangxiuyan.manage.utils.RsaUtil;

import java.security.KeyPair;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DisplayName("PasswordAuthenticationProvider")
class PasswordAuthenticationProviderTest {

    private PrincipalResolver principalResolver;
    private PasswordEncoder passwordEncoder;
    private AttackPreventionService attackPreventionService;
    private SysRoleMapper sysRoleMapper;
    private RsaKeyManager rsaKeyManager;
    private PasswordAuthenticationProvider provider;
    private String encryptedRaw;

    @BeforeEach
    void setUp() {
        principalResolver = mock(PrincipalResolver.class);
        passwordEncoder = mock(PasswordEncoder.class);
        attackPreventionService = mock(AttackPreventionService.class);
        sysRoleMapper = mock(SysRoleMapper.class);
        rsaKeyManager = mock(RsaKeyManager.class);

        KeyPair keyPair = RsaUtil.generateKeyPairDefault();
        String privateKeyBase64 = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
        String publicKeyBase64 = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        encryptedRaw = RsaUtil.encrypt("raw", publicKeyBase64);
        when(rsaKeyManager.getPrivateKeyBase64()).thenReturn(privateKeyBase64);

        provider = new PasswordAuthenticationProvider(
                principalResolver, passwordEncoder, attackPreventionService, sysRoleMapper, rsaKeyManager);
    }

    private UsernamePasswordAuthenticationToken tokenWithCtx(String userCode, String password, RequestContext ctx) {
        LoginRequestDTO request = new LoginRequestDTO();
        request.setUserCode(userCode);
        request.setPassword(password);
        UsernamePasswordAuthenticationToken token = new UsernamePasswordAuthenticationToken(request, password);
        token.setDetails(Map.of(PasswordAuthenticationProvider.DETAILS_REQUEST_CONTEXT_KEY, ctx));
        return token;
    }

    @Test
    @DisplayName("authenticate_passwordMatches_returnsAuthenticatedToken")
    void authenticate_passwordMatches_returnsAuthenticatedToken() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUserCode("alice");
        user.setPassword("hash");
        user.setStatus(1);
        user.setRoleId(2L);
        when(principalResolver.resolve(any(), any(), any())).thenReturn(user);
        when(passwordEncoder.matches("raw", "hash")).thenReturn(true);
        SysRole role = new SysRole();
        role.setRoleCode("ROLE_ADMIN");
        role.setStatus(1);
        role.setDeleteFlag(0);
        when(sysRoleMapper.selectById(2L)).thenReturn(role);

        Authentication result = provider.authenticate(
                tokenWithCtx("alice", encryptedRaw, RequestContext.of("1.1.1.1", "ua")));

        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getPrincipal()).isInstanceOf(LoginUser.class);
        assertThat(result.getAuthorities()).extracting("authority").contains("ROLE_ADMIN");
        verify(attackPreventionService).checkLoginAttempt("1", "1.1.1.1");
        verify(attackPreventionService).recordSuccessfulLogin("1");
        verify(attackPreventionService, never()).recordFailedAttempt(any(), any(), any());
    }

    @Test
    @DisplayName("authenticate_wrongPassword_recordsFailedAttemptAndThrows")
    void authenticate_wrongPassword_recordsFailedAttemptAndThrows() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUserCode("alice");
        user.setPassword("hash");
        user.setStatus(1);
        when(principalResolver.resolve(any(), any(), any())).thenReturn(user);
        when(passwordEncoder.matches("raw", "hash")).thenReturn(false);

        assertThatThrownBy(() -> provider.authenticate(
                tokenWithCtx("alice", encryptedRaw, RequestContext.of("1.1.1.1", "ua"))))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("business.auth.wrong.password");

        verify(attackPreventionService).recordFailedAttempt(eq("1"), eq("alice"), eq("1.1.1.1"));
        verify(attackPreventionService, never()).recordSuccessfulLogin(any());
    }

    @Test
    @DisplayName("authenticate_disabledAccount_throwsBusinessException")
    void authenticate_disabledAccount_throwsBusinessException() {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUserCode("alice");
        user.setPassword("hash");
        user.setStatus(0);
        when(principalResolver.resolve(any(), any(), any())).thenReturn(user);

        assertThatThrownBy(() -> provider.authenticate(
                tokenWithCtx("alice", encryptedRaw, RequestContext.of("1.1.1.1", "ua"))))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("business.user.account.disabled");

        verify(attackPreventionService, never()).recordFailedAttempt(any(), any(), any());
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    @DisplayName("authenticate_userNotFound_propagatesBusinessException")
    void authenticate_userNotFound_propagatesBusinessException() {
        when(principalResolver.resolve(any(), any(), any())).thenThrow(
                new BusinessException("business.auth.user.not.exists", "User does not exist"));

        assertThatThrownBy(() -> provider.authenticate(
                tokenWithCtx("nobody", encryptedRaw, RequestContext.of("1.1.1.1", "ua"))))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("business.auth.user.not.exists");

        verify(attackPreventionService, never()).recordFailedAttempt(any(), any(), any());
    }

    @Test
    @DisplayName("supports_usernamePasswordToken_returnsTrue")
    void supports_usernamePasswordToken_returnsTrue() {
        assertThat(provider.supports(UsernamePasswordAuthenticationToken.class)).isTrue();
    }
}
