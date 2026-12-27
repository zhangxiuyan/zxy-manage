package xyz.zhangxiuyan.manage.constants;

public final class SecurityConstants {

    public static final String[] PUBLIC_MATCHERS = {
            "/api/**",
            "/public/**",
            "/sys/user/register",
            "/sys/login",
            "/sys/login/refresh",
            "/sys/login/second-step-code",
            "/v3/api-docs/**",
            "/doc.html",
            "/swagger-ui/**",
            "/webjars/**"
    };

    private SecurityConstants() {
    }

}
