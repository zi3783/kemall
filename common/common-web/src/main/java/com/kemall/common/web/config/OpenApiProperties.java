package com.kemall.common.web.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 接口文档公共配置（前缀 {@code kemall.common.openapi}）。
 * <p>
 * 各服务只需配置 {@code spring.application.name}，标题缺省取该值。
 */
@Data
@ConfigurationProperties(prefix = "kemall.common.openapi")
public class OpenApiProperties {

    /** 是否启用 OpenAPI 文档（生产环境可关闭） */
    private boolean enabled = true;

    /** 文档标题，缺省取 spring.application.name */
    private String title;

    /** 文档描述 */
    private String description = "";

    /** 文档版本 */
    private String version = "1.0.0";

    /** 可选的服务地址（如网关地址），配置后写入 servers */
    private String serverUrl;
}
