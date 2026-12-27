package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.service.JwtService;
import xyz.zhangxiuyan.manage.service.TokenFamilyService;
import xyz.zhangxiuyan.manage.service.TokenStoreService;

import java.util.List;

/**
 * 签发 access + refresh token，写入 Redis，并创建 token family。
 */
@Component
@Order(20)
public final class TokenIssuanceStep implements PostAuthStep {

    private final JwtService jwtService;
    private final TokenStoreService tokenStoreService;
    private final TokenFamilyService tokenFamilyService;

    @Value("${jwt.access-token-expiration-seconds:900}")
    private long accessTokenExpirationSeconds;

    @Value("${jwt.refresh-token-expiration-seconds:604800}")
    private long refreshTokenExpirationSeconds;

    public TokenIssuanceStep(JwtService jwtService,
                              TokenStoreService tokenStoreService,
                              TokenFamilyService tokenFamilyService) {
        this.jwtService = jwtService;
        this.tokenStoreService = tokenStoreService;
        this.tokenFamilyService = tokenFamilyService;
    }

    @Override
    public boolean execute(AuthContext context) {
        LoginUser user = context.getUser();
        List<String> roles = user.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .toList();

        String accessToken = jwtService.generateAccessToken(user.getUsername(), user.getId().toString(), roles);
        String refreshToken = jwtService.generateRefreshToken();
        String familyId = tokenFamilyService.createTokenFamily(user.getId().toString());

        tokenStoreService.storeRefreshToken(
                refreshToken,
                user.getUsername(),
                user.getId().toString(),
                context.getRequestContext().userAgent(),
                context.getRequestContext().ipAddress(),
                refreshTokenExpirationSeconds,
                familyId
        );

        context.setAccessToken(accessToken);
        context.setRefreshToken(refreshToken);
        context.setFamilyId(familyId);
        return true;
    }

    @Override
    public int order() { return 20; }

    public long getAccessTokenExpirationSeconds() {
        return accessTokenExpirationSeconds;
    }
}
