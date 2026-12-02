package com.kemall.product.media.application.support;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 媒体引用与对象存储相关配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "kemall.media")
public class MediaProperties {

    /** 允许的媒体域名白名单，为空表示不限制 */
    private List<String> allowedHosts = new ArrayList<>();

    /** 是否校验 URL 扩展名（严格模式：无扩展名或扩展名不匹配均拒绝） */
    private boolean verifyExtension = true;

    private List<String> allowedImageExtensions = new ArrayList<>(List.of("jpg", "jpeg", "png", "webp", "gif"));

    private List<String> allowedVideoExtensions = new ArrayList<>(List.of("mp4", "webm"));

    /** 图片大小上限（由文件服务执行，本服务仅声明约束） */
    private int maxImageSizeMb = 5;

    /** 视频大小上限（由文件服务执行，本服务仅声明约束） */
    private int maxVideoSizeMb = 100;
}
