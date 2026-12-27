package xyz.zhangxiuyan.manage.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.constants.SystemConstant;
import xyz.zhangxiuyan.manage.enums.SystemParameterEnum;
import xyz.zhangxiuyan.manage.entity.SysParameter;
import xyz.zhangxiuyan.manage.entity.dto.LoginRequestDTO;
import xyz.zhangxiuyan.manage.entity.vo.LoginResponseVO;
import xyz.zhangxiuyan.manage.service.SysLoginService;
import xyz.zhangxiuyan.manage.service.SysParameterService;
import xyz.zhangxiuyan.manage.service.auth.AuthenticationPipeline;
import xyz.zhangxiuyan.manage.service.auth.RequestContext;
import xyz.zhangxiuyan.manage.service.auth.TokenLifecycleService;

/**
 * 登录服务门面 — 仅做请求上下文抽取与委托。
 */
@Service
public class SysLoginServiceImpl implements SysLoginService {

    private final AuthenticationPipeline authenticationPipeline;
    private final TokenLifecycleService tokenLifecycleService;
    private final SysParameterService sysParameterService;

    public SysLoginServiceImpl(AuthenticationPipeline authenticationPipeline,
                                TokenLifecycleService tokenLifecycleService,
                                SysParameterService sysParameterService) {
        this.authenticationPipeline = authenticationPipeline;
        this.tokenLifecycleService = tokenLifecycleService;
        this.sysParameterService = sysParameterService;
    }

    @Override
    public LoginResponseVO userLogin(LoginRequestDTO loginRequest,
                                      HttpServletRequest request,
                                      HttpServletResponse response) {
        return authenticationPipeline.login(loginRequest, RequestContext.from(request));
    }

    @Override
    public LoginResponseVO refreshToken(String refreshToken,
                                         HttpServletRequest request,
                                         HttpServletResponse response) {
        return tokenLifecycleService.refreshToken(refreshToken, request);
    }

    @Override
    public void logout(String accessToken, String refreshToken) {
        tokenLifecycleService.logout(accessToken, refreshToken);
    }

    @Override
    public String secondStepCode() {
        SysParameter parameter = sysParameterService.getOne(new LambdaQueryWrapper<SysParameter>()
                .eq(SysParameter::getParameterDeleteMark, SystemConstant.DEFAULT_DELETE_FLAG)
                .eq(SysParameter::getParameterKey, SystemConstant.SECOND_STEP_CODE));
        if (parameter == null) {
            return SystemParameterEnum.OFF.getValue();
        }
        return parameter.getParameterValue();
    }
}
