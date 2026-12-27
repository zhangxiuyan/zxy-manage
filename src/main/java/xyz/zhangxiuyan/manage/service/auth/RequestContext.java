package xyz.zhangxiuyan.manage.service.auth;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 登录请求上下文：从 HttpServletRequest 中抽取的、与凭证无关的环境信息。
 * 在 Pipeline 各步骤间传递。
 */
public record RequestContext(String ipAddress, String userAgent) {

    public static RequestContext of(String ipAddress, String userAgent) {
        return new RequestContext(ipAddress != null ? ipAddress : "unknown",
                userAgent != null ? userAgent : "unknown");
    }

    /** 从 HttpServletRequest 抽取 IP 与 User-Agent。 */
    public static RequestContext from(HttpServletRequest request) {
        return of(extractClientIp(request), request.getHeader("User-Agent"));
    }

    /** 顺序检查常见代理 header，回退到 remoteAddr。 */
    static String extractClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("HTTP_CLIENT_IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("HTTP_X_FORWARDED_FOR");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}
