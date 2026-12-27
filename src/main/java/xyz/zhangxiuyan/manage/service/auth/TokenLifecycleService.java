package xyz.zhangxiuyan.manage.service.auth;

import jakarta.servlet.http.HttpServletRequest;
import xyz.zhangxiuyan.manage.entity.vo.LoginResponseVO;

/**
 * 令牌生命周期管理：刷新与登出。
 * 与 {@link AuthenticationPipeline} 分离，因为这两个流程不走 authentication。
 */
public interface TokenLifecycleService {

    LoginResponseVO refreshToken(String refreshToken, HttpServletRequest request);

    void logout(String accessToken, String refreshToken);
}
