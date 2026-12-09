package com.kemall.inventory;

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
 * 库存服务启动类。
 *
 * <p>各限界上下文的 Mapper 统一放在 {@code infrastructure.persistence.mapper} 包下并标注
 * {@link Mapper}，这里按包根 + 注解扫描，新增子域无需修改启动类。</p>
 *
 * <p>{@link EnableDubbo} 扫描 {@code com.kemall.inventory} 下的 {@code @DubboService}；
 * {@link EnableScheduling} 启用 Spring 定时任务（过期预占释放，后期可迁移 xxl-job）。</p>
 */
@Slf4j
@SpringBootApplication
@EnableDubbo(scanBasePackages = "com.kemall.inventory")
@EnableScheduling
@MapperScan(basePackages = "com.kemall.inventory", annotationClass = Mapper.class)
public class InventoryApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(InventoryApplication.class, args);
        log.info("||----------------------||");
        log.info("InventoryApplication Started");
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
