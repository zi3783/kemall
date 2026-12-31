package com.kemall.seckill;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 秒杀服务启动类。
 *
 * <p>技术栈约束：WebFlux + 函数式路由（{@code RouterFunction}/{@code HandlerFunction}），
 * 数据访问走 Spring Data R2DBC，Redis 走 Redisson 响应式客户端，<b>全链路禁止阻塞调用</b>。</p>
 *
 * <p>业务边界：本服务只做「秒杀闸门」——限购预占、库存桶原子扣减、请求状态与 Stream 事件；
 * 订单创建由 trade 消费 Stream 转发后的消息完成。</p>
 */
@Slf4j
@SpringBootApplication
@ConfigurationPropertiesScan
public class SeckillApplication {

    public static void main(String[] args) {
        SpringApplication.run(SeckillApplication.class, args);
        log.info("||----------------------||");
        log.info("SeckillApplication Started");
        log.info("||----------------------||");
    }
}
