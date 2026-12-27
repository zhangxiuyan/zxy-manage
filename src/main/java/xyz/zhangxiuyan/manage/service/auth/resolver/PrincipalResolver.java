package xyz.zhangxiuyan.manage.service.auth.resolver;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.entity.SysUser;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.service.SysUserService;

/**
 * 根据 principal 字段定位用户。
 * 规则：根据请求中存在值的字段名（userCode / email / mobile）查询，三选一。
 */
@Component
public class PrincipalResolver {

    private final SysUserService sysUserService;

    public PrincipalResolver(SysUserService sysUserService) {
        this.sysUserService = sysUserService;
    }

    /**
     * @param userCode 用户编码（可空）
     * @param email    邮箱（可空）
     * @param mobile   手机号（可空）
     * @return 未删除的用户实体
     * @throws BusinessException 未提供或提供多个标识、用户不存在
     */
    public SysUser resolve(String userCode, String email, String mobile) {
        long present = countPresent(userCode) + countPresent(email) + countPresent(mobile);
        if (present != 1) {
            throw new BusinessException("business.user.principal.required",
                    "Exactly one of userCode/email/mobile is required");
        }

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getDeleted, 0);

        if (isPresent(userCode)) {
            wrapper.eq(SysUser::getUserCode, userCode);
        } else if (isPresent(email)) {
            wrapper.eq(SysUser::getEmail, email);
        } else {
            wrapper.eq(SysUser::getMobile, mobile);
        }

        SysUser user = sysUserService.getOne(wrapper);
        if (user == null) {
            throw new BusinessException("business.auth.user.not.exists", "User does not exist");
        }
        return user;
    }

    private static long countPresent(String s) {
        return isPresent(s) ? 1L : 0L;
    }

    private static boolean isPresent(String s) {
        return s != null && !s.isBlank();
    }
}
