package xyz.zhangxiuyan.manage.service.auth.pipeline;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.service.MfaService;

/**
 * 检查用户是否启用 MFA；若是，在上下文标记 mfaRequired。
 * Phase 2 保持原有行为：不短路，后续 TokenIssuanceStep 仍会签发令牌。
 */
@Component
@Order(10)
public final class MfaGateStep implements PostAuthStep {

    private final MfaService mfaService;

    public MfaGateStep(MfaService mfaService) {
        this.mfaService = mfaService;
    }

    @Override
    public boolean execute(AuthContext context) {
        boolean enabled = mfaService.isMfaEnabled(context.getUser().getId());
        context.setMfaRequired(enabled);
        return true;
    }

    @Override
    public int order() { return 10; }
}
