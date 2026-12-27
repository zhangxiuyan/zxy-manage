package xyz.zhangxiuyan.manage.service.auth.provider;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 密码登录的 AuthenticationProvider。
 * <p>
 * 流程：
 * <ol>
 *   <li>PrincipalResolver 解析用户</li>
 *   <li>AttackPreventionService.checkLoginAttempt 检查账户锁定与 IP 限流</li>
 *   <li>校验账号状态</li>
 *   <li>BCrypt 比对密码；失败时 recordFailedAttempt 后抛 BusinessException</li>
 *   <li>成功时 recordSuccessfulLogin，返回带 LoginUser principal 的 authenticated token</li>
 * </ol>
 * 抛 BusinessException 而非 BadCredentialsException 以复用 GlobalExceptionHandler 的 i18n。
 */
@Component
public class PasswordAuthenticationProvider implements AuthenticationProvider {

    public static final String DETAILS_REQUEST_CONTEXT_KEY = "requestContext";

    private final PrincipalResolver principalResolver;
    private final PasswordEncoder passwordEncoder;
    private final AttackPreventionService attackPreventionService;
    private final SysRoleMapper sysRoleMapper;
    private final RsaKeyManager rsaKeyManager;

    public PasswordAuthenticationProvider(PrincipalResolver principalResolver,
                                          PasswordEncoder passwordEncoder,
                                          AttackPreventionService attackPreventionService,
                                          SysRoleMapper sysRoleMapper,
                                          RsaKeyManager rsaKeyManager) {
        this.principalResolver = principalResolver;
        this.passwordEncoder = passwordEncoder;
        this.attackPreventionService = attackPreventionService;
        this.sysRoleMapper = sysRoleMapper;
        this.rsaKeyManager = rsaKeyManager;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        LoginRequestDTO request = (LoginRequestDTO) authentication.getPrincipal();
        String rawPassword = (String) authentication.getCredentials();
        RequestContext ctx = extractContext(authentication);

        SysUser user = principalResolver.resolve(request.getUserCode(), request.getEmail(), request.getMobile());

        attackPreventionService.checkLoginAttempt(user.getId().toString(), ctx.ipAddress());

        if (user.getStatus() == null || user.getStatus() == 0) {
            throw new BusinessException("business.user.account.disabled", "Account is disabled");
        }

        if (!passwordEncoder.matches(
                RsaUtil.decrypt(rawPassword, rsaKeyManager.getPrivateKeyBase64()),
                user.getPassword())) {
            attackPreventionService.recordFailedAttempt(
                    user.getId().toString(), user.getUserCode(), ctx.ipAddress());
            throw new BusinessException("business.auth.wrong.password", "Wrong password");
        }

        attackPreventionService.recordSuccessfulLogin(user.getId().toString());

        LoginUser loginUser = toLoginUser(user);
        return new UsernamePasswordAuthenticationToken(
                loginUser, null, loginUser.getAuthorities());
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private RequestContext extractContext(Authentication authentication) {
        Object details = authentication.getDetails();
        if (details instanceof Map<?, ?> map) {
            Object ctx = map.get(DETAILS_REQUEST_CONTEXT_KEY);
            if (ctx instanceof RequestContext requestContext) {
                return requestContext;
            }
        }
        return RequestContext.of("unknown", "unknown");
    }

    private LoginUser toLoginUser(SysUser user) {
        LoginUser loginUser = new LoginUser();
        loginUser.setId(user.getId());
        loginUser.setUsername(user.getUserCode());
        loginUser.setPassword(user.getPassword());
        loginUser.setNickname(user.getNickname());
        loginUser.setEmail(user.getEmail());
        loginUser.setPhone(user.getMobile());
        loginUser.setEnabled(user.getStatus() != null && user.getStatus() == 1);
        loginUser.setLocked(false);
        loginUser.setAuthorities(loadAuthorities(user.getRoleId()));
        return loginUser;
    }

    private List<GrantedAuthority> loadAuthorities(Long roleId) {
        if (roleId == null) {
            return Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"));
        }
        SysRole role = sysRoleMapper.selectById(roleId);
        if (role == null || role.getDeleteFlag() != 0 || role.getStatus() != 1) {
            return Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"));
        }
        return Collections.singletonList(new SimpleGrantedAuthority(role.getRoleCode()));
    }
}
