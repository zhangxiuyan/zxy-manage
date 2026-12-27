package xyz.zhangxiuyan.manage.reader.source;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboundPolicyTest {

    private final ReaderOnlineProperties props = new ReaderOnlineProperties();

    private OutboundPolicy policyWith(HostResolver resolver) {
        return new OutboundPolicy(props, resolver);
    }

    private HostResolver systemResolver() {
        return InetAddress::getAllByName;
    }

    @Test
    @DisplayName("默认阻断 loopback、私网、link-local、元数据、IPv6 ULA 等地址")
    void blocksProhibitedAddresses() throws Exception {
        String[] blocked = {
                "127.0.0.1", "10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.1.10",
                "169.254.169.254", "100.100.100.200", "0.0.0.0", "224.0.0.1",
                "::1", "fc00::1", "fe80::1", "ff02::1", "2001:db8::1"
        };
        for (String ip : blocked) {
            assertThat(OutboundPolicy.isProhibitedAddress(InetAddress.getByName(ip)))
                    .as("address %s should be prohibited", ip).isTrue();
        }
        byte[] mapped = new byte[16];
        mapped[10] = (byte) 0xFF;
        mapped[11] = (byte) 0xFF;
        mapped[12] = 10;
        mapped[13] = 0;
        mapped[14] = 0;
        mapped[15] = 1;
        assertThat(OutboundPolicy.isProhibitedAddress(InetAddress.getByAddress(mapped))).isTrue();
        assertThat(OutboundPolicy.isProhibitedAddress(InetAddress.getByName("93.184.216.34"))).isFalse();
        assertThat(OutboundPolicy.isProhibitedAddress(InetAddress.getByName("2606:2800:220:1:248:1893:25c8:1946"))).isFalse();
    }

    @Test
    @DisplayName("编码 IP（十进制/短格式）与 IPv4-mapped IPv6 地址被拦截")
    void blocksEncodedAndMappedIp() {
        OutboundPolicy policy = policyWith(systemResolver());
        assertBlocked(() -> policy.validateAndResolve(URI.create("http://2130706433/")));
        assertBlocked(() -> policy.validateAndResolve(URI.create("http://127.1/")));
        assertBlocked(() -> policy.validateAndResolve(URI.create("http://[::ffff:127.0.0.1]/")));
        assertBlocked(() -> policy.validateAndResolve(URI.create("http://[::ffff:10.0.0.1]/")));
        // 十六进制/八进制混淆形式即便无法解析也绝不会被放行（解析失败按网络错误拒绝）
        assertThatThrownBy(() -> policy.validateAndResolve(URI.create("http://0x7f.0.0.1/")))
                .isInstanceOf(OutboundRequestException.class);
    }

    @Test
    @DisplayName("解析到私网地址的公网域名被拦截")
    void blocksHostnameResolvingToPrivate() {
        HostResolver resolver = host -> new InetAddress[]{InetAddress.getByName("192.168.1.10")};
        OutboundPolicy policy = policyWith(resolver);
        assertBlocked(() -> policy.validateAndResolve(URI.create("http://evil.example.com/")));
    }

    @Test
    @DisplayName("DNS rebinding：首次公网通过，第二次重解析为私网被拦截；混合答案同样拒绝")
    void blocksDnsRebinding() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HostResolver resolver = host -> calls.getAndIncrement() == 0
                ? new InetAddress[]{InetAddress.getByName("93.184.216.34")}
                : new InetAddress[]{InetAddress.getByName("127.0.0.1")};
        OutboundPolicy policy = policyWith(resolver);
        URI uri = URI.create("https://rebind.example.com/");
        assertThat(policy.validateAndResolve(uri).addresses()).hasSize(1);
        assertBlocked(() -> policy.validateAndResolve(uri));
    }

    @Test
    @DisplayName("公网域名与多地址全部为公网时允许")
    void allowsPublicAddresses() throws Exception {
        HostResolver resolver = host -> new InetAddress[]{
                InetAddress.getByName("93.184.216.34"), InetAddress.getByName("93.184.216.35")};
        OutboundPolicy policy = policyWith(resolver);
        assertThat(policy.validateAndResolve(URI.create("https://example.com/a?b=c")).port()).isEqualTo(443);
    }

    @Test
    @DisplayName("仅 http/https 与默认 80/443 端口允许")
    void blocksSchemeAndPort() {
        OutboundPolicy policy = policyWith(host -> new InetAddress[]{InetAddress.getByName("93.184.216.34")});
        assertBlocked(() -> policy.validateUri("ftp://example.com/"));
        assertBlocked(() -> policy.validateUri("file:///etc/passwd"));
        assertBlocked(() -> policy.validateUri("gopher://example.com/"));
        assertBlocked(() -> policy.validateUri("http://example.com:8080/"));
        assertBlocked(() -> policy.validateUri("http://user:pass@example.com/"));
        assertThat(policy.validateUri("http://example.com/").getScheme()).isEqualTo("http");
        assertThat(policy.validateUri("https://example.com/").getScheme()).isEqualTo("https");
    }

    @Test
    @DisplayName("私网/非标端口仅能通过全局 host+port 精确 allowlist 放行")
    void allowlistExactHostAndPort() throws Exception {
        props.setPrivateAllowlist(List.of("nas.local:8080"));
        HostResolver resolver = host -> new InetAddress[]{InetAddress.getByName("192.168.1.20")};
        OutboundPolicy policy = policyWith(resolver);
        assertThat(policy.validateAndResolve(URI.create("http://nas.local:8080/file")).port()).isEqualTo(8080);
        assertBlocked(() -> policy.validateAndResolve(URI.create("http://nas.local:8081/file")));
        assertBlocked(() -> policy.validateAndResolve(URI.create("http://other.local:8080/file")));
    }

    @Test
    @DisplayName("重定向到私网/非法协议被拦截；相对跳转解析正确")
    void redirectValidation() {
        OutboundPolicy policy = policyWith(systemResolver());
        URI current = URI.create("https://example.com/a/b");
        assertThat(policy.resolveRedirect(current, "/c?x=1").toString()).isEqualTo("https://example.com/c?x=1");
        assertBlocked(() -> policy.resolveRedirect(current, "file:///etc/passwd"));
        assertBlocked(() -> policy.resolveRedirect(current, "http://example.com:8080/x"));
        URI next = policy.resolveRedirect(current, "http://127.0.0.1/admin");
        assertBlocked(() -> policy.validateAndResolve(next));
    }

    @Test
    @DisplayName("未知域名解析失败返回 NETWORK 异常")
    void unknownHost() {
        HostResolver resolver = host -> {
            throw new UnknownHostException(host);
        };
        OutboundPolicy policy = policyWith(resolver);
        assertThatThrownBy(() -> policy.validateAndResolve(URI.create("https://unknown.invalid/")))
                .isInstanceOf(OutboundRequestException.class)
                .satisfies(e -> assertThat(((OutboundRequestException) e).getKind())
                        .isEqualTo(OutboundRequestException.Kind.NETWORK));
    }

    private void assertBlocked(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(OutboundRequestException.class)
                .satisfies(e -> assertThat(((OutboundRequestException) e).getKind())
                        .isEqualTo(OutboundRequestException.Kind.BLOCKED));
    }
}
