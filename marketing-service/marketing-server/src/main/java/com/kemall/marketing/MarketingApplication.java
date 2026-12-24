package com.kemall.marketing;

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
 * 营销服务启动类。
 *
 * <p>Mapper 统一放在各子域 {@code infrastructure.persistence.mapper} 包下并标注 {@link Mapper}，
 * 这里按包根 + 注解扫描，新增子域无需修改启动类。</p>
 *
 * <p>{@link EnableDubbo} 扫描 {@code com.kemall.marketing} 下的 {@code @DubboService}
 * （营销计算 / 优惠券等 RPC，供 trade 下单时调用）；{@link EnableScheduling} 启用 Outbox
 * 到期投递、优惠券过期扫描等定时任务。</p>
 */
@Slf4j
@SpringBootApplication
@EnableDubbo(scanBasePackages = "com.kemall.marketing")
@EnableScheduling
@MapperScan(basePackages = "com.kemall.marketing", annotationClass = Mapper.class)
public class MarketingApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(MarketingApplication.class, args);
        log.info("||----------------------||");
        log.info("MarketingApplication Started");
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
