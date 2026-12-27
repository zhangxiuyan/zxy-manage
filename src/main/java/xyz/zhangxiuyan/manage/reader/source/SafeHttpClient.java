package xyz.zhangxiuyan.manage.reader.source;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * 唯一出站 HTTP 客户端：所有书源与图片代理请求必须经此。
 * 直接连接经 {@link OutboundPolicy} 校验过的 IP（防 DNS rebinding），
 * 手动逐跳跟随重定向并逐跳重新解析校验，流式读取并强制响应大小上限与超时。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SafeHttpClient {

    private static final int MAX_HEADER_BYTES = 64 * 1024;
    private static final int MAX_HEADER_LINES = 200;
    private static final String DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";

    private final OutboundPolicy outboundPolicy;
    private final ReaderOnlineProperties properties;

    public SafeHttpResponse execute(SafeHttpRequest request) {
        String method = request.method() == null ? "GET" : request.method().toUpperCase(Locale.ROOT);
        if (!"GET".equals(method) && !"POST".equals(method)) {
            throw new OutboundRequestException(OutboundRequestException.Kind.BLOCKED, "method not allowed");
        }
        byte[] body = request.body();
        Map<String, String> headers = sanitizeHeaders(request.headers());
        URI current = outboundPolicy.validateUri(request.url());
        int maxRedirects = properties.getMaxRedirects();

        for (int hop = 0; hop <= maxRedirects; hop++) {
            OutboundPolicy.ValidatedTarget target = outboundPolicy.validateAndResolve(current);
            InetAddress address = target.addresses().get(0);
            RawResponse raw = sendOnce(target, address, method, headers, body, request);
            if (isRedirect(raw.status)) {
                if (hop >= maxRedirects) {
                    throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK,
                            raw.status, "too many redirects");
                }
                String location = firstHeader(raw.headers, "location");
                URI next = outboundPolicy.resolveRedirect(current, location);
                if (raw.status == 303 || ((raw.status == 301 || raw.status == 302) && "POST".equals(method))) {
                    method = "GET";
                    body = null;
                    headers.remove("content-type");
                }
                current = next;
                continue;
            }
            return new SafeHttpResponse(raw.status, raw.headers, raw.body, current.toString(),
                    raw.contentType, raw.charset);
        }
        throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "too many redirects");
    }

    private RawResponse sendOnce(OutboundPolicy.ValidatedTarget target, InetAddress address,
                                 String method, Map<String, String> headers, byte[] body,
                                 SafeHttpRequest request) {
        URI uri = target.uri();
        String host = target.host();
        int port = target.port();
        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        int connectTimeout = request.connectTimeoutMs() != null
                ? request.connectTimeoutMs() : properties.getConnectTimeoutMs();
        int readTimeout = request.readTimeoutMs() != null
                ? request.readTimeoutMs() : properties.getReadTimeoutMs();
        int totalTimeout = request.totalTimeoutMs() != null
                ? request.totalTimeoutMs() : properties.getRequestTimeoutMs();
        long deadline = System.currentTimeMillis() + totalTimeout;

        Socket plainSocket = new Socket();
        try {
            plainSocket.connect(new InetSocketAddress(address, port), connectTimeout);
            Socket socket = plainSocket;
            if (https) {
                SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
                SSLSocket sslSocket = (SSLSocket) factory.createSocket(plainSocket, host, port, true);
                SSLParameters params = sslSocket.getSSLParameters();
                params.setEndpointIdentificationAlgorithm("HTTPS");
                try {
                    params.setServerNames(List.of(new SNIHostName(host)));
                } catch (IllegalArgumentException ignored) {
                    // 纯 IP 主机名不设置 SNI
                }
                sslSocket.setSSLParameters(params);
                sslSocket.setSoTimeout(clampTimeout(readTimeout, deadline));
                sslSocket.startHandshake();
                socket = sslSocket;
            }

            String path = buildRequestPath(uri);
            String requestText = buildRequestHead(method, host, port, https, path, headers, body);
            OutputStream out = socket.getOutputStream();
            out.write(requestText.getBytes(StandardCharsets.ISO_8859_1));
            if (body != null && body.length > 0) {
                out.write(body);
            }
            out.flush();

            InputStream in = socket.getInputStream();
            StatusAndHeaders head = readHead(in, deadline, readTimeout);
            int maxBytes = request.maxResponseBytes() > 0
                    ? request.maxResponseBytes()
                    : properties.getMaxJsonBytes();
            byte[] rawBody = readBody(in, head, maxBytes, deadline, readTimeout);
            String contentEncoding = firstHeader(head.headers, "content-encoding");
            byte[] decodedBody = decodeContentEncoding(rawBody, contentEncoding, maxBytes, head.status);
            String contentType = firstHeader(head.headers, "content-type");
            return new RawResponse(head.status, head.headers, decodedBody, null,
                    contentType, parseCharset(contentType));
        } catch (SocketTimeoutException e) {
            throw new OutboundRequestException(OutboundRequestException.Kind.TIMEOUT, "request timeout");
        } catch (OutboundRequestException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            if (System.currentTimeMillis() >= deadline) {
                throw new OutboundRequestException(OutboundRequestException.Kind.TIMEOUT, "request timeout");
            }
            throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK,
                    "network error: " + e.getClass().getSimpleName(), e);
        } finally {
            try {
                plainSocket.close();
            } catch (IOException ignored) {
                // ignore
            }
        }
    }

    private String buildRequestHead(String method, String host, int port, boolean https, String path,
                                    Map<String, String> headers, byte[] body) {
        StringBuilder sb = new StringBuilder();
        sb.append(method).append(' ').append(path).append(" HTTP/1.1\r\n");
        boolean defaultPort = (https && port == 443) || (!https && port == 80);
        String hostHeader = defaultPort ? host : host + ":" + port;
        if (host.contains(":") && !host.startsWith("[")) {
            hostHeader = "[" + host + "]" + (defaultPort ? "" : ":" + port);
        }
        sb.append("Host: ").append(hostHeader).append("\r\n");
        if (!headers.containsKey("user-agent")) {
            sb.append("User-Agent: ").append(DEFAULT_USER_AGENT).append("\r\n");
        }
        if (!headers.containsKey("accept")) {
            sb.append("Accept: text/html,application/xhtml+xml,application/json,*/*;q=0.8\r\n");
        }
        if (!headers.containsKey("accept-encoding")) {
            sb.append("Accept-Encoding: identity\r\n");
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            sb.append(entry.getKey()).append(": ").append(entry.getValue()).append("\r\n");
        }
        if (body != null && body.length > 0) {
            sb.append("Content-Length: ").append(body.length).append("\r\n");
        }
        sb.append("Connection: close\r\n\r\n");
        return sb.toString();
    }

    private String buildRequestPath(URI uri) {
        String rawPath = uri.getRawPath();
        if (rawPath == null || rawPath.isEmpty()) {
            rawPath = "/";
        }
        String query = uri.getRawQuery();
        return query == null || query.isEmpty() ? rawPath : rawPath + "?" + query;
    }

    private Map<String, String> sanitizeHeaders(Map<String, String> source) {
        Map<String, String> result = new LinkedHashMap<>();
        if (source == null) {
            return result;
        }
        for (Map.Entry<String, String> entry : source.entrySet()) {
            String name = entry.getKey();
            String value = entry.getValue();
            if (name == null || value == null) {
                continue;
            }
            String trimmedName = name.trim();
            if (trimmedName.isEmpty() || trimmedName.indexOf(':') >= 0
                    || trimmedName.indexOf('\r') >= 0 || trimmedName.indexOf('\n') >= 0) {
                continue;
            }
            String lower = trimmedName.toLowerCase(Locale.ROOT);
            if ("host".equals(lower) || "content-length".equals(lower) || "connection".equals(lower)
                    || "transfer-encoding".equals(lower) || "expect".equals(lower)) {
                continue;
            }
            String safeValue = value.replace("\r", "").replace("\n", "");
            result.put(lower, safeValue);
        }
        return result;
    }

    private StatusAndHeaders readHead(InputStream in, long deadline, int readTimeout) throws IOException {
        String statusLine = readLine(in, deadline, readTimeout, MAX_HEADER_BYTES);
        if (statusLine == null) {
            throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "empty response");
        }
        String[] parts = statusLine.split(" ", 3);
        if (parts.length < 2 || !parts[0].startsWith("HTTP/")) {
            throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "invalid status line");
        }
        int status = Integer.parseInt(parts[1]);
        Map<String, List<String>> headers = new LinkedHashMap<>();
        int budget = MAX_HEADER_BYTES;
        for (int i = 0; i < MAX_HEADER_LINES; i++) {
            String line = readLine(in, deadline, readTimeout, budget);
            if (line == null || line.isEmpty()) {
                break;
            }
            budget -= line.length() + 2;
            if (budget < 0) {
                throw new OutboundRequestException(OutboundRequestException.Kind.TOO_LARGE,
                        status, "response headers too large");
            }
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String name = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = line.substring(colon + 1).trim();
            headers.computeIfAbsent(name, k -> new ArrayList<>()).add(value);
        }
        return new StatusAndHeaders(status, headers);
    }

    private String readLine(InputStream in, long deadline, int readTimeout, int limit) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        while (true) {
            ensureDeadline(deadline);
            int b = in.read();
            if (b == -1) {
                return line.size() == 0 ? null : line.toString(StandardCharsets.ISO_8859_1);
            }
            if (b == '\n') {
                byte[] bytes = line.toByteArray();
                int len = bytes.length;
                if (len > 0 && bytes[len - 1] == '\r') {
                    len--;
                }
                return new String(bytes, 0, len, StandardCharsets.ISO_8859_1);
            }
            if (line.size() >= limit) {
                throw new OutboundRequestException(OutboundRequestException.Kind.TOO_LARGE,
                        "response header line too large");
            }
            line.write(b);
        }
    }

    private byte[] readBody(InputStream in, StatusAndHeaders head, int maxBytes,
                            long deadline, int readTimeout) throws IOException {
        String transferEncoding = firstHeader(head.headers, "transfer-encoding");
        if (transferEncoding != null && transferEncoding.toLowerCase(Locale.ROOT).contains("chunked")) {
            return readChunked(in, maxBytes, deadline);
        }
        String contentLength = firstHeader(head.headers, "content-length");
        if (contentLength != null) {
            long length;
            try {
                length = Long.parseLong(contentLength.trim());
            } catch (NumberFormatException e) {
                throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "invalid content-length");
            }
            if (length > maxBytes) {
                throw new OutboundRequestException(OutboundRequestException.Kind.TOO_LARGE,
                        head.status, "response too large");
            }
            return readExact(in, (int) Math.max(0, length), maxBytes, deadline, head.status);
        }
        return readUntilEof(in, maxBytes, deadline, head.status);
    }

    private byte[] readExact(InputStream in, int length, int maxBytes, long deadline, int status) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(length, 64 * 1024));
        byte[] buffer = new byte[8192];
        int remaining = length;
        while (remaining > 0) {
            ensureDeadline(deadline);
            int read = in.read(buffer, 0, Math.min(buffer.length, remaining));
            if (read == -1) {
                break;
            }
            out.write(buffer, 0, read);
            remaining -= read;
            if (out.size() > maxBytes) {
                throw new OutboundRequestException(OutboundRequestException.Kind.TOO_LARGE, status, "response too large");
            }
        }
        return out.toByteArray();
    }

    private byte[] readUntilEof(InputStream in, int maxBytes, long deadline, int status) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            ensureDeadline(deadline);
            out.write(buffer, 0, read);
            if (out.size() > maxBytes) {
                throw new OutboundRequestException(OutboundRequestException.Kind.TOO_LARGE, status, "response too large");
            }
        }
        return out.toByteArray();
    }

    private byte[] readChunked(InputStream in, int maxBytes, long deadline) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (true) {
            String sizeLine = readLine(in, deadline, properties.getReadTimeoutMs(), 128);
            if (sizeLine == null) {
                throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "truncated chunked body");
            }
            int semicolon = sizeLine.indexOf(';');
            String hex = (semicolon >= 0 ? sizeLine.substring(0, semicolon) : sizeLine).trim();
            int size;
            try {
                size = Integer.parseInt(hex, 16);
            } catch (NumberFormatException e) {
                throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "invalid chunk size");
            }
            if (size == 0) {
                // 消费 trailer 直到空行
                while (true) {
                    String trailer = readLine(in, deadline, properties.getReadTimeoutMs(), MAX_HEADER_BYTES);
                    if (trailer == null || trailer.isEmpty()) {
                        break;
                    }
                }
                return out.toByteArray();
            }
            if (out.size() + (long) size > maxBytes) {
                throw new OutboundRequestException(OutboundRequestException.Kind.TOO_LARGE, "response too large");
            }
            int remaining = size;
            while (remaining > 0) {
                ensureDeadline(deadline);
                int read = in.read(buffer, 0, Math.min(buffer.length, remaining));
                if (read == -1) {
                    throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "truncated chunk");
                }
                out.write(buffer, 0, read);
                remaining -= read;
            }
            readLine(in, deadline, properties.getReadTimeoutMs(), 8); // CRLF
        }
    }

    private byte[] decodeContentEncoding(byte[] body, String contentEncoding, int maxBytes, Integer status) {
        if (contentEncoding == null || body.length == 0) {
            return body;
        }
        String lower = contentEncoding.toLowerCase(Locale.ROOT);
        try {
            InputStream stream = null;
            if (lower.contains("gzip")) {
                stream = new GZIPInputStream(new ByteArrayInputStream(body));
            } else if (lower.contains("deflate")) {
                stream = new InflaterInputStream(new ByteArrayInputStream(body));
            }
            if (stream == null) {
                return body;
            }
            try (InputStream in = stream) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    if (out.size() > maxBytes) {
                        throw new OutboundRequestException(OutboundRequestException.Kind.TOO_LARGE,
                                status, "decompressed response too large");
                    }
                }
                return out.toByteArray();
            }
        } catch (IOException e) {
            throw new OutboundRequestException(OutboundRequestException.Kind.NETWORK, "invalid compressed response");
        }
    }

    private void ensureDeadline(long deadline) throws SocketTimeoutException {
        if (System.currentTimeMillis() >= deadline) {
            throw new SocketTimeoutException("deadline exceeded");
        }
    }

    private int clampTimeout(int readTimeout, long deadline) {
        long remaining = Math.max(1, deadline - System.currentTimeMillis());
        return (int) Math.min(readTimeout, remaining);
    }

    private boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private String firstHeader(Map<String, List<String>> headers, String name) {
        List<String> values = headers.get(name);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    private String parseCharset(String contentType) {
        if (contentType == null) {
            return null;
        }
        for (String part : contentType.split(";")) {
            String trimmed = part.trim();
            if (trimmed.toLowerCase(Locale.ROOT).startsWith("charset=")) {
                String value = trimmed.substring("charset=".length()).trim();
                if (value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2) {
                    value = value.substring(1, value.length() - 1);
                }
                return value;
            }
        }
        return null;
    }

    private record StatusAndHeaders(int status, Map<String, List<String>> headers) {
    }

    private record RawResponse(int status, Map<String, List<String>> headers, byte[] body,
                               String location, String contentType, String charset) {
    }
}
