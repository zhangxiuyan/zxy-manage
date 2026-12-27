package xyz.zhangxiuyan.manage.config.xss;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("XssRequestWrapper")
class XssRequestWrapperTest {

    @Test
    @DisplayName("getInputStream_returnsBodyUnchanged")
    void getInputStream_returnsBodyUnchanged() throws Exception {
        String body = "{\"password\":\"<b>ENC$$$</b>\"}";
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/x");
        req.setContentType("application/json");
        req.setContent(body.getBytes(StandardCharsets.UTF_8));

        XssRequestWrapper wrapper = new XssRequestWrapper(req);

        try (BufferedReader r = wrapper.getReader()) {
            StringBuilder read = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) {
                read.append(line);
            }
            assertThat(read.toString()).isEqualTo(body);
        }
    }

    @Test
    @DisplayName("getParameter_passthrough_noUrlEncoding")
    void getParameter_passthrough_noUrlEncoding() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
        req.addParameter("q", "a b");
        XssRequestWrapper wrapper = new XssRequestWrapper(req);

        // 不再 URL 编码；Spring 已解码，二次编码会破坏下游消费
        assertThat(wrapper.getParameter("q")).isEqualTo("a b");
    }

    @Test
    @DisplayName("getHeader_stripsControlChars")
    void getHeader_stripsControlChars() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
        req.addHeader("X-Test", "abc\r\ndef");
        XssRequestWrapper wrapper = new XssRequestWrapper(req);

        assertThat(wrapper.getHeader("X-Test")).isEqualTo("abcdef");
    }
}
