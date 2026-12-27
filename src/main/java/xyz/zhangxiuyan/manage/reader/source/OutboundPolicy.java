package xyz.zhangxiuyan.manage.reader.source;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;

import java.net.IDN;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 出站请求安全策略：仅 http/https；端口默认 80/443；解析 DNS 后逐 IP 校验并阻断
 * loopback/私网/link-local/云元数据/IPv4-mapped IPv6 等；私网与受限端口仅能通过
 * 管理员维护的全局 host+port 精确 allowlist 放行。
 */
@Component
@RequiredArgsConstructor
public class OutboundPolicy {

    private final ReaderOnlineProperties properties;
    private final HostResolver hostResolver;

    public record ValidatedTarget(URI uri, String host, int port, List<InetAddress> addresses) {
    }

    /**
     * 校验 URL 基础约束（协议、主机、端口、userinfo），不触发 DNS。
     */
    public URI validateUri(String url) {
        if (url == null || url.isBlank()) {
            throw blocked("empty url");
        }
        URI uri;
        try {
            uri = new URI(url.trim());
        } catch (URISyntaxException e) {
            throw blocked("invalid url");
        }
        return validateUri(uri);
    }

    public URI validateUri(URI uri) {
        if (uri == null) {
            throw blocked("empty url");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw blocked("disallowed scheme");
        }
        if (uri.getRawUserInfo() != null) {
            throw blocked("userinfo not allowed");
        }
        String host = normalizedHost(uri);
        if (host == null || host.isEmpty()) {
            throw blocked("missing host");
        }
        int port = effectivePort(uri);
        if (port < 1 || port > 65535) {
            throw blocked("invalid port");
        }
        if (!isAllowlisted(host, port) && !properties.getAllowedPorts().contains(port)) {
            throw blocked("disallowed port");
        }
        return uri;
    }

    /**
     * 解析主机并校验所有返回 IP。每次调用都重新解析（用于逐跳校验与缓解 DNS rebinding）。
     */
    public ValidatedTarget validateAndResolve(URI uri) {
        URI valid = validateUri(uri);
        String host = normalizedHost(valid);
        int port = effectivePort(valid);
        InetAddress[] resolved;
        try {
            resolved = hostResolver.resolve(host);
        } catch (UnknownHostException e) {
            throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "dns resolution failed");
        }
        if (resolved == null || resolved.length == 0) {
            throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "dns resolution failed");
        }
        List<InetAddress> addresses = new ArrayList<>(List.of(resolved));
        if (!isAllowlisted(host, port)) {
            for (InetAddress address : addresses) {
                if (isProhibitedAddress(address)) {
                    throw blocked("prohibited destination address");
                }
            }
        }
        return new ValidatedTarget(valid, host, port, addresses);
    }

    public URI resolveRedirect(URI current, String location) {
        if (location == null || location.isBlank()) {
            throw blocked("missing redirect location");
        }
        try {
            URI next = current.resolve(location.trim());
            return validateUri(next);
        } catch (IllegalArgumentException e) {
            throw blocked("invalid redirect location");
        }
    }

    public boolean isAllowlisted(String host, int port) {
        if (host == null) {
            return false;
        }
        String key = host.toLowerCase(Locale.ROOT) + ":" + port;
        for (String entry : properties.getPrivateAllowlist()) {
            if (entry != null && key.equals(entry.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    public int effectivePort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        return "https".equals(scheme) ? 443 : 80;
    }

    public String normalizedHost(URI uri) {
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return null;
        }
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        if (host.isEmpty()) {
            return null;
        }
        // 纯数字/十六进制等 IPv4 字面量由 InetAddress 解析，不做 IDN 转换
        if (isIpLiteral(host)) {
            return host.toLowerCase(Locale.ROOT);
        }
        try {
            return IDN.toASCII(host).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            throw blocked("invalid host");
        }
    }

    private boolean isIpLiteral(String host) {
        if (host.contains(":")) {
            return true;
        }
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (!(Character.isDigit(c) || c == '.' || c == 'x' || c == 'X'
                    || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 判断地址是否属于禁止出站的目标（loopback/私网/link-local/云元数据/多播/保留段等）。
     */
    public static boolean isProhibitedAddress(InetAddress address) {
        if (address == null) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            return isProhibitedIpv4(bytes, 0);
        }
        if (bytes.length == 16) {
            if (isIpv4Mapped(bytes) || isNat64(bytes)) {
                return isProhibitedIpv4(bytes, 12);
            }
            if (isAllZero(bytes, 0, 16)) {
                return true; // ::
            }
            if (isAllZero(bytes, 0, 15) && bytes[15] == 1) {
                return true; // ::1
            }
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            if ((b0 & 0xFE) == 0xFC) {
                return true; // fc00::/7 unique local
            }
            if (b0 == 0xFE && (b1 & 0xC0) == 0x80) {
                return true; // fe80::/10 link-local
            }
            if (b0 == 0xFF) {
                return true; // multicast
            }
            if (b0 == 0x20 && b1 == 0x01 && (bytes[2] & 0xFF) == 0x0D && (bytes[3] & 0xFF) == 0xB8) {
                return true; // 2001:db8::/32 documentation
            }
            return false;
        }
        return true;
    }

    private static boolean isProhibitedIpv4(byte[] bytes, int offset) {
        int first = bytes[offset] & 0xFF;
        int second = bytes[offset + 1] & 0xFF;
        if (first == 0) {
            return true; // 0.0.0.0/8
        }
        if (first == 10) {
            return true; // 10/8
        }
        if (first == 127) {
            return true; // loopback
        }
        if (first == 100 && second >= 64 && second <= 127) {
            return true; // 100.64/10 CGNAT（含云元数据 100.100.100.200）
        }
        if (first == 169 && second == 254) {
            return true; // link-local（含云元数据 169.254.169.254）
        }
        if (first == 172 && second >= 16 && second <= 31) {
            return true; // 172.16/12
        }
        if (first == 192 && second == 168) {
            return true; // 192.168/16
        }
        if (first == 192 && second == 0 && (bytes[offset + 2] & 0xFF) == 0) {
            return true; // 192.0.0.0/24
        }
        if (first == 198 && (second == 18 || second == 19)) {
            return true; // 198.18/15 benchmarking
        }
        // 224/4 multicast, 240/4 reserved, 255.255.255.255 broadcast
        return first >= 224;
    }

    private static boolean isIpv4Mapped(byte[] bytes) {
        return isAllZero(bytes, 0, 10)
                && (bytes[10] & 0xFF) == 0xFF
                && (bytes[11] & 0xFF) == 0xFF;
    }

    private static boolean isNat64(byte[] bytes) {
        return (bytes[0] & 0xFF) == 0x00 && (bytes[1] & 0xFF) == 0x64
                && (bytes[2] & 0xFF) == 0xFF && (bytes[3] & 0xFF) == 0x9B
                && isAllZero(bytes, 4, 12);
    }

    private static boolean isAllZero(byte[] bytes, int from, int to) {
        for (int i = from; i < to; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return true;
    }

    private OutboundRequestException blocked(String reason) {
        return new OutboundRequestException(OutboundRequestException.Kind.BLOCKED, reason);
    }
}
