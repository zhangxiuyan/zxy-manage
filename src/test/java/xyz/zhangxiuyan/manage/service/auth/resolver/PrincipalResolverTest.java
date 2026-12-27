package xyz.zhangxiuyan.manage.service.auth.resolver;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.entity.SysUser;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.service.SysUserService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("PrincipalResolver")
class PrincipalResolverTest {

    private final SysUserService sysUserService = mock(SysUserService.class);
    private final PrincipalResolver resolver = new PrincipalResolver(sysUserService);

    @Test
    @DisplayName("resolve_byUserCode_returnsUser")
    void resolve_byUserCode_returnsUser() {
        SysUser stub = new SysUser();
        when(sysUserService.getOne(any())).thenReturn(stub);

        SysUser out = resolver.resolve("alice", null, null);

        assertThat(out).isSameAs(stub);
    }

    @Test
    @DisplayName("resolve_byEmail_returnsUser")
    void resolve_byEmail_returnsUser() {
        SysUser stub = new SysUser();
        when(sysUserService.getOne(any())).thenReturn(stub);

        SysUser out = resolver.resolve(null, "alice@example.com", null);

        assertThat(out).isSameAs(stub);
    }

    @Test
    @DisplayName("resolve_byMobile_returnsUser")
    void resolve_byMobile_returnsUser() {
        SysUser stub = new SysUser();
        when(sysUserService.getOne(any())).thenReturn(stub);

        SysUser out = resolver.resolve(null, null, "13800138000");

        assertThat(out).isSameAs(stub);
    }

    @Test
    @DisplayName("resolve_noIdentifier_throws")
    void resolve_noIdentifier_throws() {
        assertThatThrownBy(() -> resolver.resolve(null, null, null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("business.user.principal.required");
    }

    @Test
    @DisplayName("resolve_multipleIdentifiers_throws")
    void resolve_multipleIdentifiers_throws() {
        assertThatThrownBy(() -> resolver.resolve("alice", "alice@example.com", null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("business.user.principal.required");
    }

    @Test
    @DisplayName("resolve_unknownUser_throwsBusinessException")
    void resolve_unknownUser_throwsBusinessException() {
        when(sysUserService.getOne(any())).thenReturn(null);

        assertThatThrownBy(() -> resolver.resolve("nobody", null, null))
                .isInstanceOf(BusinessException.class);
    }
}
