package com.kemall.product.media.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.product.api.dto.media.CreateMediaRequest;
import com.kemall.product.api.dto.media.MediaInfo;
import com.kemall.product.api.dto.media.SortMediaItem;
import com.kemall.product.api.dto.media.SortMediaRequest;
import com.kemall.product.api.dto.media.UpdateMediaRequest;
import com.kemall.product.media.application.support.MediaScopeFactory;
import com.kemall.product.media.application.support.MediaUrlValidator;
import com.kemall.product.media.domain.exception.MediaBusinessException;
import com.kemall.product.media.domain.exception.MediaErrorCode;
import com.kemall.product.media.domain.model.ProductMedia;
import com.kemall.product.media.domain.repository.MediaRepository;
import com.kemall.product.media.infrastructure.persistence.mapper.MediaReferenceMapper;
import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商品媒体应用服务。
 *
 * <p>文件上传由独立文件服务负责，本服务只维护媒体引用与业务校验。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MediaAppService {

    private static final Set<Integer> MEDIA_TYPES = Set.of(1, 2);

    private static final Set<Integer> MEDIA_USAGES = Set.of(1, 2, 3, 4);

    private static final int USAGE_MAIN = 1;

    private static final int USAGE_SKU = 4;

    private static final int TYPE_IMAGE = 1;

    private final MediaRepository mediaRepository;

    private final MediaReferenceMapper mediaReferenceMapper;

    private final MediaUrlValidator mediaUrlValidator;

    private final SyncVersionRepository syncVersionRepository;

    public List<MediaInfo> list(MediaScopeFactory.ShopScope scope, Long spuId,
                                Integer mediaUsage, Integer mediaType) {
        validateSpu(scope, spuId);
        validateType(mediaType);
        validateUsage(mediaUsage);
        return mediaRepository.findBySpuId(scope.tenantId(), scope.shopId(), spuId, mediaUsage, mediaType)
                .stream()
                .map(this::toInfo)
                .toList();
    }

    public MediaInfo get(MediaScopeFactory.ShopScope scope, Long spuId, Long mediaId) {
        validateSpu(scope, spuId);
        return toInfo(requireMedia(scope, spuId, mediaId));
    }

    @Transactional(rollbackFor = Exception.class)
    public MediaInfo create(MediaScopeFactory.ShopScope scope, Long spuId, CreateMediaRequest request) {
        validateSpu(scope, spuId);
        validateType(request.getMediaType());
        validateUsage(request.getMediaUsage());
        validateUsageRules(scope, spuId, request.getMediaType(), request.getMediaUsage(), request.getSkuId());
        mediaUrlValidator.validateMediaUrl(request.getMediaUrl(), request.getMediaType());
        String thumbnailUrl = normalizeThumbnail(request.getThumbnailUrl());
        int sortNo = request.getSortNo() == null
                ? (int) mediaRepository.countBySpuId(scope.tenantId(), scope.shopId(), spuId)
                : request.getSortNo();

        ProductMedia media = ProductMedia.builder()
                .id(IdWorker.getId())
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .spuId(spuId)
                .skuId(request.getMediaUsage() == USAGE_SKU ? request.getSkuId() : null)
                .mediaType(request.getMediaType())
                .mediaUsage(request.getMediaUsage())
                .mediaUrl(request.getMediaUrl().trim())
                .thumbnailUrl(thumbnailUrl)
                .sortNo(sortNo)
                .build();
        mediaRepository.insert(media);
        if (media.getMediaUsage() == USAGE_MAIN) {
            replaceMainImages(scope, spuId, media.getId());
        }
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[MEDIA] 新增媒体 spuId={} mediaId={} type={} usage={}",
                spuId, media.getId(), media.getMediaType(), media.getMediaUsage());
        return toInfo(media);
    }

    @Transactional(rollbackFor = Exception.class)
    public MediaInfo update(MediaScopeFactory.ShopScope scope, Long spuId, Long mediaId,
                            UpdateMediaRequest request) {
        validateSpu(scope, spuId);
        ProductMedia current = requireMedia(scope, spuId, mediaId);
        int mediaType = request.getMediaType() == null ? current.getMediaType() : request.getMediaType();
        int mediaUsage = request.getMediaUsage() == null ? current.getMediaUsage() : request.getMediaUsage();
        validateType(mediaType);
        validateUsage(mediaUsage);
        validateUsageRules(scope, spuId, mediaType, mediaUsage, current.getSkuId());

        String mediaUrl = request.getMediaUrl() == null || request.getMediaUrl().isBlank()
                ? current.getMediaUrl() : request.getMediaUrl().trim();
        mediaUrlValidator.validateMediaUrl(mediaUrl, mediaType);
        String thumbnailUrl;
        if (request.getThumbnailUrl() == null) {
            thumbnailUrl = current.getThumbnailUrl();
        } else {
            thumbnailUrl = normalizeThumbnail(request.getThumbnailUrl());
        }
        int sortNo = request.getSortNo() == null ? current.getSortNo() : request.getSortNo();

        mediaRepository.update(mediaId, mediaType, mediaUsage, mediaUrl, thumbnailUrl, sortNo);
        if (mediaUsage == USAGE_MAIN) {
            replaceMainImages(scope, spuId, mediaId);
        }
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[MEDIA] 修改媒体 spuId={} mediaId={} type={} usage={}", spuId, mediaId, mediaType, mediaUsage);
        return toInfo(requireMedia(scope, spuId, mediaId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(MediaScopeFactory.ShopScope scope, Long spuId, Long mediaId) {
        validateSpu(scope, spuId);
        requireMedia(scope, spuId, mediaId);
        mediaRepository.deleteById(mediaId);
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[MEDIA] 删除媒体 spuId={} mediaId={}", spuId, mediaId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void sort(MediaScopeFactory.ShopScope scope, Long spuId, SortMediaRequest request) {
        validateSpu(scope, spuId);
        Set<Long> ids = new HashSet<>();
        for (SortMediaItem item : request.getItems()) {
            if (!ids.add(item.getId())) {
                throw new MediaBusinessException(MediaErrorCode.MEDIA_REQUEST_INVALID,
                        Map.of("duplicatedId", item.getId()));
            }
        }
        Set<Long> owned = mediaRepository.findBySpuId(scope.tenantId(), scope.shopId(), spuId, null, null)
                .stream()
                .map(ProductMedia::getId)
                .collect(Collectors.toSet());
        for (Long id : ids) {
            if (!owned.contains(id)) {
                throw new MediaBusinessException(MediaErrorCode.MEDIA_NOT_FOUND,
                        Map.of("spuId", spuId, "mediaId", id));
            }
        }
        for (SortMediaItem item : request.getItems()) {
            mediaRepository.updateSortNo(item.getId(), item.getSortNo());
        }
        syncVersionRepository.bump(scope.tenantId(), scope.shopId(), spuId);
        log.info("[MEDIA] 媒体排序 spuId={} size={}", spuId, request.getItems().size());
    }

    /** 用途与 SKU 归属约束。 */
    private void validateUsageRules(MediaScopeFactory.ShopScope scope, Long spuId, Integer mediaType,
                                    Integer mediaUsage, Long skuId) {
        if (mediaUsage == USAGE_MAIN) {
            if (mediaType != TYPE_IMAGE) {
                throw new MediaBusinessException(MediaErrorCode.MEDIA_MAIN_IMAGE_TYPE_INVALID,
                        Map.of("spuId", spuId, "mediaType", mediaType));
            }
            if (skuId != null) {
                throw new MediaBusinessException(MediaErrorCode.MEDIA_REQUEST_INVALID,
                        Map.of("spuId", spuId, "reason", "主图不允许绑定 SKU"));
            }
            return;
        }
        if (mediaUsage == USAGE_SKU) {
            if (skuId == null) {
                throw new MediaBusinessException(MediaErrorCode.MEDIA_REQUEST_INVALID,
                        Map.of("spuId", spuId, "reason", "SKU 媒体必须指定 skuId"));
            }
            if (mediaReferenceMapper.countSku(scope.tenantId(), scope.shopId(), spuId, skuId) == 0) {
                throw new MediaBusinessException(MediaErrorCode.MEDIA_SKU_NOT_FOUND,
                        Map.of("spuId", spuId, "skuId", skuId));
            }
            return;
        }
        if (skuId != null) {
            throw new MediaBusinessException(MediaErrorCode.MEDIA_REQUEST_INVALID,
                    Map.of("spuId", spuId, "reason", "轮播图/详情图不允许绑定 SKU"));
        }
    }

    /** 主图自动替换：软删同 SPU 下其他主图。 */
    private void replaceMainImages(MediaScopeFactory.ShopScope scope, Long spuId, Long keepMediaId) {
        List<Long> others = mediaRepository.findOtherMainImageIds(
                scope.tenantId(), scope.shopId(), spuId, keepMediaId);
        if (!others.isEmpty()) {
            mediaRepository.deleteByIds(others);
            log.info("[MEDIA] 主图自动替换 spuId={} keep={} removed={}", spuId, keepMediaId, others.size());
        }
    }

    private String normalizeThumbnail(String thumbnailUrl) {
        if (thumbnailUrl == null || thumbnailUrl.isBlank()) {
            return null;
        }
        String trimmed = thumbnailUrl.trim();
        mediaUrlValidator.validateThumbnailUrl(trimmed);
        return trimmed;
    }

    private void validateType(Integer mediaType) {
        if (mediaType != null && !MEDIA_TYPES.contains(mediaType)) {
            throw new MediaBusinessException(MediaErrorCode.MEDIA_TYPE_INVALID,
                    Map.of("mediaType", mediaType));
        }
    }

    private void validateUsage(Integer mediaUsage) {
        if (mediaUsage != null && !MEDIA_USAGES.contains(mediaUsage)) {
            throw new MediaBusinessException(MediaErrorCode.MEDIA_USAGE_INVALID,
                    Map.of("mediaUsage", mediaUsage));
        }
    }

    private void validateSpu(MediaScopeFactory.ShopScope scope, Long spuId) {
        if (mediaReferenceMapper.countSpu(scope.tenantId(), scope.shopId(), spuId) == 0) {
            throw new MediaBusinessException(MediaErrorCode.MEDIA_SPU_NOT_FOUND,
                    Map.of("spuId", spuId));
        }
    }

    private ProductMedia requireMedia(MediaScopeFactory.ShopScope scope, Long spuId, Long mediaId) {
        return mediaRepository.findByIdInScope(scope.tenantId(), scope.shopId(), spuId, mediaId)
                .orElseThrow(() -> new MediaBusinessException(MediaErrorCode.MEDIA_NOT_FOUND,
                        Map.of("spuId", spuId, "mediaId", mediaId)));
    }

    private MediaInfo toInfo(ProductMedia media) {
        return MediaInfo.builder()
                .id(media.getId())
                .spuId(media.getSpuId())
                .skuId(media.getSkuId())
                .mediaType(media.getMediaType())
                .mediaUsage(media.getMediaUsage())
                .mediaUrl(media.getMediaUrl())
                .thumbnailUrl(media.getThumbnailUrl())
                .sortNo(media.getSortNo())
                .createdAt(media.getCreatedAt())
                .build();
    }
}
