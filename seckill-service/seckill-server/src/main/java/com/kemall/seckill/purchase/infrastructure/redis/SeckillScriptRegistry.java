package com.kemall.seckill.purchase.infrastructure.redis;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Lua 脚本加载（启动时读入内存，避免每次调用读盘）。
 */
@Component
public class SeckillScriptRegistry {

    private final String limitReserve;

    private final String stockDeduct;

    private final String limitConfirm;

    private final String limitRelease;

    private final String stockCompensate;

    public SeckillScriptRegistry() {
        this.limitReserve = load("lua/limit_reserve.lua");
        this.stockDeduct = load("lua/stock_deduct.lua");
        this.limitConfirm = load("lua/limit_confirm.lua");
        this.limitRelease = load("lua/limit_release.lua");
        this.stockCompensate = load("lua/stock_compensate.lua");
    }

    public String limitReserve() {
        return limitReserve;
    }

    public String stockDeduct() {
        return stockDeduct;
    }

    public String limitConfirm() {
        return limitConfirm;
    }

    public String limitRelease() {
        return limitRelease;
    }

    public String stockCompensate() {
        return stockCompensate;
    }

    private static String load(String path) {
        try (InputStream inputStream = new ClassPathResource(path).getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("加载 Lua 脚本失败: " + path, e);
        }
    }
}
