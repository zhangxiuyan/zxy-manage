package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.entity.vo.LoginResponseVO;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;

import java.util.Comparator;
import java.util.List;

/**
 * 顺序执行所有 {@link PostAuthStep}，将结果汇聚为 {@link LoginResponseVO}。
 */
@Component
public class SessionIssuer {

    private final List<PostAuthStep> steps;
    private final TokenIssuanceStep tokenIssuanceStep;

    public SessionIssuer(List<PostAuthStep> steps, TokenIssuanceStep tokenIssuanceStep) {
        this.steps = steps.stream()
                .sorted(Comparator.comparingInt(PostAuthStep::order))
                .toList();
        this.tokenIssuanceStep = tokenIssuanceStep;
    }

    public LoginResponseVO issue(LoginUser user, RequestContext requestContext, String loginType) {
        AuthContext context = new AuthContext(user, requestContext, loginType);
        for (PostAuthStep step : steps) {
            if (!step.execute(context)) {
                break;
            }
        }
        return LoginResponseVO.builder()
                .accessToken(context.getAccessToken())
                .refreshToken(context.getRefreshToken())
                .tokenType("Bearer")
                .expiresIn(tokenIssuanceStep.getAccessTokenExpirationSeconds())
                .mfaRequired(context.isMfaRequired())
                .build();
    }
}
