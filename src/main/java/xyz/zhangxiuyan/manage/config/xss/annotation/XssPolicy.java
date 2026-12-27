package xyz.zhangxiuyan.manage.config.xss.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 字段级 XSS 处理策略。仅用于反序列化时的 String 字段（含 record 组件）。
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface XssPolicy {

    Policy value() default Policy.STRIP_HTML;

    enum Policy {
        /** 完全透传（密码/令牌/OTP 码等已加密或格式敏感字段）。 */
        NONE,
        /** 移除所有 HTML 标签（默认）。 */
        STRIP_HTML,
        /** 保留安全的富文本标签（p, b, i, ul, a[href] 等）。 */
        RICH_TEXT,
        /** URL 编码（用于会拼进 URL 的字段）。 */
        URL_ENCODE
    }
}
