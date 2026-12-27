package xyz.zhangxiuyan.manage.config.xss;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy;
import xyz.zhangxiuyan.manage.config.xss.annotation.XssPolicy.Policy;

/**
 * 测试用 controller，暴露在 /api/** 下，由 SecurityConstants.PUBLIC_MATCHERS 放行。
 */
@RestController
@RequestMapping("/api/__xss_test__")
@TestComponent
public class XssTestController {

    public record Payload(
            String title,                                  // 默认 NONE — 透传
            @XssPolicy(Policy.RICH_TEXT) String content,   // 富文本白名单
            @XssPolicy(Policy.NONE) String password) {}    // 显式 NONE — 透传

    @PostMapping("/echo")
    public Payload echo(@RequestBody Payload p) {
        return p;
    }
}
