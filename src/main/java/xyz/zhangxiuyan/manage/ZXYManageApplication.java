package xyz.zhangxiuyan.manage;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

//import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication(scanBasePackages = {
        "xyz.zhangxiuyan.manage"})
@MapperScan({"xyz.zhangxiuyan.manage.mapper", "xyz.zhangxiuyan.manage.book.mapper", "xyz.zhangxiuyan.manage.reader.mapper"})
@EnableAsync
@EnableScheduling
//@EnableDiscoveryClient
public class ZXYManageApplication extends SpringBootServletInitializer {

    public static void main(String[] args) {
        SpringApplication.run(ZXYManageApplication.class, args);
    }

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(ZXYManageApplication.class);
    }

}
