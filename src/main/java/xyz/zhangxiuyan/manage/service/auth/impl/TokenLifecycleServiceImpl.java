package xyz.zhangxiuyan.manage.service.auth.impl;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.entity.SysRole;
import xyz.zhangxiuyan.manage.entity.SysUser;
import xyz.zhangxiuyan.manage.entity.vo.LoginResponseVO;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.mapper.SysRoleMapper;
import xyz.zhangxiuyan.manage.service.JwtService;
import xyz.zhangxiuyan.manage.service.SysUserService;
import xyz.zhangxiuyan.manage.service.TokenFamilyService;
import xyz.zhangxiuyan.manage.service.TokenStoreService;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;
import xyz.zhangxiuyan.manage.service.auth.TokenLifecycleService;

import java.util.Collections;
import java.util.List;

@Service
public class TokenLifecycleServiceImpl implements TokenLifecycleService {

    private static final Logger log = LoggerFactory.getLogger(TokenLifecycleServiceImpl.class);

    private final JwtService jwtService;
    private final TokenStoreService tokenStoreService;
    private final TokenFamilyService tokenFamilyService;
    private final SysUserService sysUserService;
    private final SysRoleMapper sysRoleMapper;

    @Value("${jwt.access-token-expiration-seconds:900}")
    private long accessTokenExpirationSeconds;

    @Value("${jwt.refresh-token-expiration-seconds:604800}")
    private long refreshTokenExpirationSeconds;

    public TokenLifecycleServiceImpl(JwtService jwtService,
                                       TokenStoreService tokenStoreService,
                                       TokenFamilyService tokenFamilyService,
                                       SysUserService sysUserService,
                                       SysRoleMapper sysRoleMapper) {
        this.jwtService = jwtService;
        this.tokenStoreService = tokenStoreService;
        this.tokenFamilyService = tokenFamilyService;
        this.sysUserService = sysUserService;
        this.sysRoleMapper = sysRoleMapper;
    }

    @Override
    public LoginResponseVO refreshToken(String refreshToken, HttpServletRequest request) {
        if (!tokenStoreService.validateRefreshToken(refreshToken)) {
            throw new BusinessException("business.auth.refresh.token.invalid",
                    "Invalid or expired refresh token");
        }

        String userId = tokenStoreService.getUserIdByRefreshToken(refreshToken);
        if (userId == null) {
            throw new BusinessException("business.auth.refresh.token.invalid",
                    "Invalid or expired refresh token");
        }

        String familyId = tokenStoreService.getFamilyIdByRefreshToken(refreshToken);

        if (familyId != null && tokenFamilyService.isTokenReuseDetected(refreshToken, familyId)) {
            log.warn("Potential token reuse attack detected for userId: {}, familyId: {}", userId, familyId);
            tokenFamilyService.invalidateFamily(familyId);
            throw new BusinessException("security.token.reuse.detected",
                    "Security violation detected");
        }

        SysUser user = sysUserService.getById(Long.parseLong(userId));
        if (user == null || user.getDeleted() != 0) {
            throw new BusinessException("business.auth.user.not.exists", "User does not exist");
        }
        if (user.getStatus() == 0) {
            throw new BusinessException("business.user.account.disabled", "Account is disabled");
        }

        List<String> roles = loadUserRoles(user.getRoleId());

        String newFamilyId = familyId != null
                ? tokenFamilyService.advanceTokenFamily(refreshToken, familyId)
                : tokenFamilyService.createTokenFamily(user.getId().toString());

        tokenStoreService.revokeRefreshToken(refreshToken);

        String newAccessToken = jwtService.generateAccessToken(
                user.getUserCode(), user.getId().toString(), roles);
        String newRefreshToken = jwtService.generateRefreshToken();

        RequestContext ctx = RequestContext.from(request);
        tokenStoreService.storeRefreshToken(
                newRefreshToken,
                user.getUserCode(),
                user.getId().toString(),
                ctx.userAgent(),
                ctx.ipAddress(),
                refreshTokenExpirationSeconds,
                newFamilyId
        );

        return LoginResponseVO.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshToken)
                .tokenType("Bearer")
                .expiresIn(accessTokenExpirationSeconds)
                .mfaRequired(false)
                .build();
    }

    @Override
    public void logout(String accessToken, String refreshToken) {
        if (accessToken != null) {
            String jti = jwtService.getJti(accessToken);
            if (jti != null) {
                long ttl = jwtService.getExpirationSeconds(accessToken);
                if (ttl > 0) {
                    tokenStoreService.blacklistAccessToken(jti, ttl);
                }
            }
        }
        if (refreshToken != null) {
            String familyId = tokenStoreService.getFamilyIdByRefreshToken(refreshToken);
            if (familyId != null) {
                tokenFamilyService.invalidateFamily(familyId);
            }
            tokenStoreService.revokeRefreshToken(refreshToken);
        }
    }

    private List<String> loadUserRoles(Long roleId) {
        if (roleId == null) {
            return Collections.singletonList("ROLE_USER");
        }
        SysRole role = sysRoleMapper.selectById(roleId);
        if (role == null || role.getDeleteFlag() != 0 || role.getStatus() != 1) {
            return Collections.singletonList("ROLE_USER");
        }
        return Collections.singletonList(role.getRoleCode());
    }
}
