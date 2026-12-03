package com.kemall.datasync;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 商品数据同步服务：Canal(Kafka) → Elasticsearch。
 */
@SpringBootApplication
@EnableScheduling
@MapperScan(basePackages = "com.kemall.datasync", annotationClass = Mapper.class)
public class DataSyncApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataSyncApplication.class, args);
    }
}
