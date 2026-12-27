package xyz.zhangxiuyan.manage.service.auth;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.entity.dto.LoginRequestDTO;
import xyz.zhangxiuyan.manage.entity.vo.LoginResponseVO;
import xyz.zhangxiuyan.manage.service.auth.pipeline.SessionIssuer;
import xyz.zhangxiuyan.manage.service.auth.provider.PasswordAuthenticationProvider;

import java.util.Map;

/**
 * 登录认证编排入口。
 * <p>
 * 流程：构造 token → AuthenticationManager.authenticate → SessionIssuer 跑后置管道。
 */
@Service
public class AuthenticationPipeline {

    private final AuthenticationManager authenticationManager;
    private final SessionIssuer sessionIssuer;

    public AuthenticationPipeline(AuthenticationManager authenticationManager,
                                   SessionIssuer sessionIssuer) {
        this.authenticationManager = authenticationManager;
        this.sessionIssuer = sessionIssuer;
    }

    public LoginResponseVO login(LoginRequestDTO request, RequestContext ctx) {
        UsernamePasswordAuthenticationToken token =
                new UsernamePasswordAuthenticationToken(request, request.getPassword());
        token.setDetails(Map.of(
                PasswordAuthenticationProvider.DETAILS_REQUEST_CONTEXT_KEY, ctx));

        Authentication authed = authenticationManager.authenticate(token);
        LoginUser loginUser = (LoginUser) authed.getPrincipal();

        return sessionIssuer.issue(loginUser, ctx, "PASSWORD");
    }
}
