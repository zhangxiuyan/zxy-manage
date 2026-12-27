package xyz.zhangxiuyan.manage.service.auth.pipeline;

import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;

/**
 * 后置认证步骤共享的可变上下文。
 * 在 {@link xyz.zhangxiuyan.manage.service.auth.AuthenticationPipeline} 中由各 {@link PostAuthStep} 顺序填充。
 */
public class AuthContext {

    private final LoginUser user;
    private final RequestContext requestContext;
    private final String loginType;

    private boolean mfaRequired;
    private String accessToken;
    private String refreshToken;
    private String familyId;

    public AuthContext(LoginUser user, RequestContext requestContext, String loginType) {
        this.user = user;
        this.requestContext = requestContext;
        this.loginType = loginType;
    }

    public LoginUser getUser() { return user; }
    public RequestContext getRequestContext() { return requestContext; }
    public String getLoginType() { return loginType; }

    public boolean isMfaRequired() { return mfaRequired; }
    public void setMfaRequired(boolean mfaRequired) { this.mfaRequired = mfaRequired; }

    public String getAccessToken() { return accessToken; }
    public void setAccessToken(String accessToken) { this.accessToken = accessToken; }

    public String getRefreshToken() { return refreshToken; }
    public void setRefreshToken(String refreshToken) { this.refreshToken = refreshToken; }

    public String getFamilyId() { return familyId; }
    public void setFamilyId(String familyId) { this.familyId = familyId; }
}
