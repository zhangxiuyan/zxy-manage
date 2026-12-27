package xyz.zhangxiuyan.manage.reader.source;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * 主机名解析抽象，便于单元测试模拟 DNS（含 DNS rebinding 场景）。
 */
public interface HostResolver {

    InetAddress[] resolve(String host) throws UnknownHostException;
}
