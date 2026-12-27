package xyz.zhangxiuyan.manage.service.auth.pipeline;

/**
 * 后置认证步骤。在 {@code AuthenticationManager.authenticate} 成功后顺序执行。
 * 返回 true 表示继续下一步；false 表示短路（不执行后续步骤）。
 */
public sealed interface PostAuthStep
        permits MfaGateStep, TokenIssuanceStep, SessionTrackingStep, LoginLogStep {

    boolean execute(AuthContext context);

    /** 步骤在链中的顺序（小→大）。 */
    int order();
}
