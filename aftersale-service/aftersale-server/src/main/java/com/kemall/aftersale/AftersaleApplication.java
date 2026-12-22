package com.kemall.aftersale;

import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.net.InetAddress;

/**
 * 售后服务启动类。
 *
 * <p>Mapper 统一放在 {@code infrastructure.persistence.mapper} 包下并标注 {@link Mapper}，
 * 这里按包根 + 注解扫描，新增子域无需修改启动类。</p>
 *
 * <p>{@link EnableScheduling} 启用 Outbox 到期投递定时任务（售后事件对外投递）。</p>
 */
@Slf4j
@SpringBootApplication
@EnableScheduling
@MapperScan(basePackages = "com.kemall.aftersale", annotationClass = Mapper.class)
public class AftersaleApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(AftersaleApplication.class, args);
        log.info("||----------------------||");
        log.info("AftersaleApplication Started");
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
