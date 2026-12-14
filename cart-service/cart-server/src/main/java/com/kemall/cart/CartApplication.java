package com.kemall.cart;

import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

import java.net.InetAddress;

/**
 * 购物车服务启动类。
 *
 * <p>Mapper 统一放在各子域的 infrastructure.persistence.mapper 包下并标注 {@link Mapper}，
 * 这里按包根 + 注解扫描，新增子域无需修改启动类。</p>
 *
 * <p>{@link EnableDubbo} 扫描 com.kemall.cart 下的 @DubboService（结算 RPC Provider）与
 * @DubboReference（商品快照 Consumer）。</p>
 */
@Slf4j
@SpringBootApplication
@EnableDubbo(scanBasePackages = "com.kemall.cart")
@MapperScan(basePackages = "com.kemall.cart", annotationClass = Mapper.class)
public class CartApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(CartApplication.class, args);
        log.info("||----------------------||");
        log.info("CartApplication Started");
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
