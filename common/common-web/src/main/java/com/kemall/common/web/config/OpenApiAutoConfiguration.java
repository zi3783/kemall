package com.kemall.common.web.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * OpenAPI 基础配置：统一文档标题、版本与 Bearer 安全方案。
 * <p>
 * 各服务通过 common-web 自动装配，无需重复编写文档配置代码。
 */
@AutoConfiguration
@ConditionalOnClass(OpenAPI.class)
@ConditionalOnProperty(prefix = "kemall.common.openapi", name = "enabled",
        havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(OpenApiProperties.class)
public class OpenApiAutoConfiguration {

    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI commonOpenAPI(OpenApiProperties properties, Environment environment) {
        OpenAPI openAPI = new OpenAPI()
                .info(new Info()
                        .title(resolveTitle(properties, environment))
                        .description(properties.getDescription())
                        .version(properties.getVersion()))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
        if (StringUtils.hasText(properties.getServerUrl())) {
            openAPI.addServersItem(new Server().url(properties.getServerUrl()));
        }
        return openAPI;
    }

    private String resolveTitle(OpenApiProperties properties, Environment environment) {
        if (StringUtils.hasText(properties.getTitle())) {
            return properties.getTitle();
        }
        return environment.getProperty("spring.application.name", "Kemall API");
    }
}
