package com.kemall.datasync;

import java.net.InetAddress;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.core.env.Environment;

import lombok.extern.slf4j.Slf4j;

/**
 * 商品数据同步服务：Canal(Kafka) → Elasticsearch。
 */
@SpringBootApplication
@EnableScheduling
@MapperScan(basePackages = "com.kemall.datasync", annotationClass = Mapper.class)
@Slf4j
public class DataSyncApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(DataSyncApplication.class, args);
        log.info("||----------------------||");
        log.info("DataSyncApplication Started");
        log.info("||----------------------||");
        Environment env = context.getEnvironment();
        String port = env.getProperty("local.server.port");
        String ip = "127.0.0.1";
        try {
            ip = InetAddress.getLocalHost().getHostAddress();
        } catch (Exception e) {
            // ignore
        }
    }
}
