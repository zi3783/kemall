package com.kemall.fulfill.logistics.infrastructure.persistence.repository;

import com.kemall.fulfill.logistics.domain.model.LogisticsTrack;
import com.kemall.fulfill.logistics.domain.model.LogisticsTrackSource;
import com.kemall.fulfill.logistics.domain.repository.LogisticsTrackRepository;
import com.kemall.fulfill.logistics.infrastructure.persistence.entity.LogisticsTrackPO;
import com.kemall.fulfill.logistics.infrastructure.persistence.mapper.LogisticsTrackMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 物流轨迹仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class LogisticsTrackRepositoryImpl implements LogisticsTrackRepository {

    private final LogisticsTrackMapper trackMapper;

    @Override
    public void save(LogisticsTrack track) {
        trackMapper.insert(toPO(track));
    }

    @Override
    public Optional<LogisticsTrack> findByProviderEvent(long tenantId, String carrierCode,
                                                        String providerEventId) {
        if (carrierCode == null || providerEventId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(trackMapper.selectByProviderEvent(tenantId, carrierCode, providerEventId))
                .map(this::toDomain);
    }

    @Override
    public List<LogisticsTrack> findByShipmentId(long tenantId, long shopId, long shipmentId) {
        return trackMapper.selectByShipmentId(tenantId, shopId, shipmentId).stream()
                .map(this::toDomain)
                .toList();
    }

    private LogisticsTrackPO toPO(LogisticsTrack track) {
        LogisticsTrackPO po = new LogisticsTrackPO();
        po.setId(track.getId());
        po.setTenantId(track.getTenantId());
        po.setShopId(track.getShopId());
        po.setShipmentId(track.getShipmentId());
        po.setCarrierCode(track.getCarrierCode());
        po.setTrackingNo(track.getTrackingNo());
        po.setProviderEventId(track.getProviderEventId());
        po.setTrackStatus(track.getTrackStatus());
        po.setTrackDescription(track.getTrackDescription());
        po.setLocation(track.getLocation());
        po.setOccurredAt(track.getOccurredAt());
        po.setReceivedAt(track.getReceivedAt());
        po.setSourceType(track.getSourceType() == null ? null : track.getSourceType().code());
        po.setRawPayload(track.getRawPayload());
        return po;
    }

    private LogisticsTrack toDomain(LogisticsTrackPO po) {
        return LogisticsTrack.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .shipmentId(po.getShipmentId())
                .carrierCode(po.getCarrierCode())
                .trackingNo(po.getTrackingNo())
                .providerEventId(po.getProviderEventId())
                .trackStatus(po.getTrackStatus())
                .trackDescription(po.getTrackDescription())
                .location(po.getLocation())
                .occurredAt(po.getOccurredAt())
                .receivedAt(po.getReceivedAt())
                .sourceType(LogisticsTrackSource.fromCode(po.getSourceType()))
                .rawPayload(po.getRawPayload())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
