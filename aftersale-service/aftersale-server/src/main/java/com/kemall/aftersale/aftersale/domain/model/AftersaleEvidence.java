package com.kemall.aftersale.aftersale.domain.model;

import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 售后凭证（aftersale_evidence）：申请/审核阶段上传的图片或视频。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AftersaleEvidence {

    /** 图片 */
    public static final int MEDIA_IMAGE = 1;

    /** 视频 */
    public static final int MEDIA_VIDEO = 2;

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    /** 可选：关联售后明细 */
    private Long aftersaleItemId;

    /** 1图片 2视频 */
    private Integer mediaType;

    /** 文件 URL 或对象存储 Key */
    private String fileUrl;

    private String fileName;

    private Long fileSize;

    private Integer sortOrder;

    private LocalDateTime createdAt;

    public static AftersaleEvidence create(Long id, Long tenantId, Long shopId, Long aftersaleId,
                                           Long aftersaleItemId, Integer mediaType, String fileUrl,
                                           String fileName, Long fileSize, int sortOrder) {
        if (mediaType == null || (mediaType != MEDIA_IMAGE && mediaType != MEDIA_VIDEO)) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "mediaType invalid"));
        }
        if (fileUrl == null || fileUrl.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.AFTERSALE_PAYLOAD_INVALID,
                    Map.of("rule", "fileUrl required"));
        }
        return AftersaleEvidence.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .aftersaleId(aftersaleId)
                .aftersaleItemId(aftersaleItemId)
                .mediaType(mediaType)
                .fileUrl(fileUrl)
                .fileName(fileName)
                .fileSize(fileSize)
                .sortOrder(sortOrder)
                .build();
    }
}
