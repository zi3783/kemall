package com.kemall.pay;

import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.InetAddress;

/**
 * 支付服务启动类。
 *
 * <p>Mapper 统一放在 {@code infrastructure.persistence.mapper} 包下并标注 {@link Mapper}，
 * 这里按包根 + 注解扫描，新增子域无需修改启动类。</p>
 *
 * <p>{@link EnableDubbo} 扫描 {@code com.kemall.pay} 下的 {@code @DubboService}；
 * {@link EnableScheduling} 启用 Outbox 到期投递定时任务（支付结果事件回投交易服务）。</p>
 */
@Slf4j
@SpringBootApplication
@EnableDubbo(scanBasePackages = "com.kemall.pay")
@EnableScheduling
@MapperScan(basePackages = "com.kemall.pay", annotationClass = Mapper.class)
public class PayApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(PayApplication.class, args);
        log.info("||----------------------||");
        log.info("PayApplication Started");
        log.info("||----------------------||");
        Environment env = context.getEnvironment();
        String port = env.getProperty("local.server.port");
        String ip = "127.0.0.1";
        try {
            ip = InetAddress.getLocalHost().getHostAddress();
        } catch (Exception e) {
            // ignore
        }
        System.out.println("==========> 应用启动完成，访问地址: http://" + ip + ":" + port + "/doc.html");
    }
}
