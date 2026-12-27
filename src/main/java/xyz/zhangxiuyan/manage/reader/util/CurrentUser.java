package xyz.zhangxiuyan.manage.reader.util;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import xyz.zhangxiuyan.manage.entity.LoginUser;
import xyz.zhangxiuyan.manage.exception.BusinessException;

/**
 * 阅读模块从 SecurityContext 获取当前登录用户。
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static Long id() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            throw new BusinessException("business.auth.token.invalid");
        }
        return loginUser.getId();
    }
}
