package com.kemall.common.data.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 数据层公共配置。
 */
@Data
@ConfigurationProperties(prefix = "kemall.common.data")
public class CommonDataProperties {

    private Tenant tenant = new Tenant();

    @Data
    public static class Tenant {

        /** 是否启用租户拦截器，默认关闭；IAM 不启用 */
        private boolean enabled = false;

        /** 不参与租户过滤的表 */
        private List<String> ignoreTables = new ArrayList<>();
    }
}
