package xyz.zhangxiuyan.manage.config.xss;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import xyz.zhangxiuyan.manage.config.xss.jackson.XssJacksonModule;

@Configuration
public class XssJacksonConfig {

    @Bean
    public XssJacksonModule xssJacksonModule() {
        return new XssJacksonModule();
    }
}
