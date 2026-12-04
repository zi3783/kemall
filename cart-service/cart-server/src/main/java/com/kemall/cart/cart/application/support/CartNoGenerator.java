package com.kemall.cart.cart.application.support;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import org.springframework.stereotype.Component;

/**
 * 购物车业务编号生成器：C + 雪花 ID，长度稳定且全局唯一。
 */
@Component
public class CartNoGenerator {

    private static final String PREFIX = "C";

    public String next() {
        return PREFIX + IdWorker.getId();
    }
}
