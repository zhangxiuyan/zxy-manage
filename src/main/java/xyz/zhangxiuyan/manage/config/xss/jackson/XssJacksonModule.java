package xyz.zhangxiuyan.manage.config.xss.jackson;

import com.fasterxml.jackson.databind.module.SimpleModule;

/**
 * 全局 Jackson 模块，安装 {@link XssBeanDeserializerModifier}。
 * 由 Spring Boot 的 Jackson2ObjectMapperBuilder 自动注册（当作为 Spring bean 暴露时）。
 */
public class XssJacksonModule extends SimpleModule {

    public XssJacksonModule() {
        super("XssJacksonModule");
        setDeserializerModifier(new XssBeanDeserializerModifier());
    }
}
