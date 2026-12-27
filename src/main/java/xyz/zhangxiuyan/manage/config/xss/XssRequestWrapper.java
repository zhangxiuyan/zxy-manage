package xyz.zhangxiuyan.manage.config.xss;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * HTTP 请求包装器。
 * <p>
 * 职责仅限：剥离 Header 控制字符（RFC 7230，防 header 注入）。
 * <p>
 * 不再处理 Query 参数与 Body：
 * <ul>
 *   <li>Query — Spring 的 @RequestParam 已正确解码，二次 URL 编码会破坏下游消费</li>
 *   <li>Body — 由 {@link xyz.zhangxiuyan.manage.config.xss.jackson.XssJacksonModule}
 *       在反序列化时按 {@link xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy} 处理；
 *       默认 NONE，依赖前端框架转义 + Bean Validation。Body 流原样透传，不预读缓存，
 *       否则会提前耗尽 multipart/form-data 请求体导致无法解析 part</li>
 * </ul>
 */
public class XssRequestWrapper extends HttpServletRequestWrapper {

    public XssRequestWrapper(HttpServletRequest request) {
        super(request);
    }

    // ---- Header（剥离控制字符，RFC 7230） ----

    @Override
    public String getHeader(String name) {
        return EscapeUtils.escape(super.getHeader(name), EscapeUtils.EscapeType.ENCODE_HEADER);
    }

    @Override
    public Enumeration<String> getHeaders(String name) {
        List<String> list = Collections.list(super.getHeaders(name));
        List<String> cleaned = new ArrayList<>(list.size());
        for (String v : list) {
            cleaned.add(EscapeUtils.escape(v, EscapeUtils.EscapeType.ENCODE_HEADER));
        }
        return Collections.enumeration(cleaned);
    }
}
