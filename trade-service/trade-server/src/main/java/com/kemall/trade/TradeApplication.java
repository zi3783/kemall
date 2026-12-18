package com.kemall.trade;

import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.InetAddress;

/**
 * 交易服务启动类。
 *
 * <p>各限界上下文的 Mapper 统一放在 {@code infrastructure.persistence.mapper} 包下并标注
 * {@link Mapper}，这里按包根 + 注解扫描，新增子域无需修改启动类。</p>
 *
 * <p>{@link EnableDubbo} 扫描 {@code com.kemall.trade} 下的 {@code @DubboService} 与
 * {@code @DubboReference}；登录态经 common-security 的 rpc 子包透传。
 * {@link EnableScheduling} 启用 Outbox 到期投递定时任务（后期可迁移 xxl-job）。</p>
 */
@Slf4j
@SpringBootApplication
@EnableDubbo(scanBasePackages = "com.kemall.trade")
@EnableScheduling
@MapperScan(basePackages = "com.kemall.trade", annotationClass = Mapper.class)
public class TradeApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(TradeApplication.class, args);
        log.info("||----------------------||");
        log.info("TradeApplication Started");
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
