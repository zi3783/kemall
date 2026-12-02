package com.kemall.product.media.application.support;

import com.kemall.product.media.domain.exception.MediaBusinessException;
import com.kemall.product.media.domain.exception.MediaErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 媒体 URL 校验：协议、域名白名单、扩展名（严格模式）。
 */
@Component
@RequiredArgsConstructor
public class MediaUrlValidator {

    private static final int MAX_URL_LENGTH = 1024;

    private static final int TYPE_IMAGE = 1;

    private final MediaProperties properties;

    /** 校验媒体 URL，mediaType: 1=图片，2=视频。 */
    public void validateMediaUrl(String url, Integer mediaType) {
        URI uri = parse(url, "mediaUrl");
        validateHost(uri, url);
        if (properties.isVerifyExtension()) {
            List<String> extensions = mediaType != null && mediaType == TYPE_IMAGE
                    ? properties.getAllowedImageExtensions()
                    : properties.getAllowedVideoExtensions();
            validateExtension(uri, url, extensions);
        }
    }

    /** 校验缩略图 URL（按图片规则）。 */
    public void validateThumbnailUrl(String url) {
        URI uri = parse(url, "thumbnailUrl");
        validateHost(uri, url);
        if (properties.isVerifyExtension()) {
            validateExtension(uri, url, properties.getAllowedImageExtensions());
        }
    }

    private URI parse(String url, String field) {
        if (url == null || url.isBlank()) {
            throw invalid(field, url, "URL 不能为空");
        }
        String trimmed = url.trim();
        if (trimmed.length() > MAX_URL_LENGTH) {
            throw invalid(field, trimmed, "URL 超过长度上限");
        }
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            throw invalid(field, trimmed, "URL 格式不合法");
        }
        String scheme = uri.getScheme();
        if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            throw invalid(field, trimmed, "仅支持 http/https 协议");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw invalid(field, trimmed, "URL 缺少主机名");
        }
        return uri;
    }

    private void validateHost(URI uri, String url) {
        List<String> allowedHosts = properties.getAllowedHosts();
        if (allowedHosts == null || allowedHosts.isEmpty()) {
            return;
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        boolean matched = allowedHosts.stream()
                .filter(allowed -> allowed != null && !allowed.isBlank())
                .map(allowed -> allowed.trim().toLowerCase(Locale.ROOT))
                .anyMatch(allowed -> host.equals(allowed) || host.endsWith("." + allowed));
        if (!matched) {
            throw invalid("mediaUrl", url, "URL 域名不在允许范围内");
        }
    }

    private void validateExtension(URI uri, String url, List<String> allowedExtensions) {
        String path = uri.getPath();
        if (path == null || path.isBlank()) {
            throw invalid("mediaUrl", url, "URL 缺少扩展名");
        }
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        if (dot <= slash || dot == path.length() - 1) {
            throw invalid("mediaUrl", url, "URL 缺少扩展名");
        }
        String extension = path.substring(dot + 1).toLowerCase(Locale.ROOT);
        boolean allowed = allowedExtensions.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(item -> item.trim().toLowerCase(Locale.ROOT))
                .anyMatch(extension::equals);
        if (!allowed) {
            throw invalid("mediaUrl", url, "不支持的扩展名: " + extension);
        }
    }

    private MediaBusinessException invalid(String field, String url, String reason) {
        return new MediaBusinessException(MediaErrorCode.MEDIA_URL_INVALID,
                Map.of("field", field, "url", url == null ? "" : url, "reason", reason));
    }
}
