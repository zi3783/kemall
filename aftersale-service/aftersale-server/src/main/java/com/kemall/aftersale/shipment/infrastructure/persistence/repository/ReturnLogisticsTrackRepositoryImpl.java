package com.kemall.aftersale.shipment.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.shipment.domain.model.ReturnLogisticsTrack;
import com.kemall.aftersale.shipment.domain.repository.ReturnLogisticsTrackRepository;
import com.kemall.aftersale.shipment.infrastructure.persistence.entity.ReturnLogisticsTrackPO;
import com.kemall.aftersale.shipment.infrastructure.persistence.mapper.ReturnLogisticsTrackMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 退货物流轨迹仓储实现。
 *
 * <p>重复回调（provider_event_id 或 event_fingerprint 命中唯一键）静默忽略，
 * 语义为「已登记过」，不影响回调处理主流程。</p>
 */
@Repository
@RequiredArgsConstructor
public class ReturnLogisticsTrackRepositoryImpl implements ReturnLogisticsTrackRepository {

    private final ReturnLogisticsTrackMapper trackMapper;

    @Override
    public void save(ReturnLogisticsTrack track) {
        ReturnLogisticsTrackPO po = new ReturnLogisticsTrackPO();
        po.setId(track.getId() == null ? IdWorker.getId() : track.getId());
        po.setTenantId(track.getTenantId());
        po.setShopId(track.getShopId());
        po.setReturnShipmentId(track.getReturnShipmentId());
        po.setProviderEventId(track.getProviderEventId());
        po.setEventFingerprint(track.getEventFingerprint());
        po.setTrackStatus(track.getTrackStatus());
        po.setDescription(track.getDescription());
        po.setLocation(track.getLocation());
        po.setOccurredAt(track.getOccurredAt());
        po.setReceivedAt(track.getReceivedAt());
        po.setRawPayload(track.getRawPayload());
        try {
            trackMapper.insert(po);
        } catch (DuplicateKeyException ignored) {
            // 双幂等去重：重复回调静默忽略
        }
    }

    @Override
    public List<ReturnLogisticsTrack> findByShipment(long tenantId, long shopId, long returnShipmentId) {
        return trackMapper.selectList(new LambdaQueryWrapper<ReturnLogisticsTrackPO>()
                        .eq(ReturnLogisticsTrackPO::getTenantId, tenantId)
                        .eq(ReturnLogisticsTrackPO::getShopId, shopId)
                        .eq(ReturnLogisticsTrackPO::getReturnShipmentId, returnShipmentId)
                        .orderByAsc(ReturnLogisticsTrackPO::getOccurredAt)
                        .orderByAsc(ReturnLogisticsTrackPO::getId))
                .stream().map(this::toDomain).toList();
    }

    private ReturnLogisticsTrack toDomain(ReturnLogisticsTrackPO po) {
        return ReturnLogisticsTrack.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .returnShipmentId(po.getReturnShipmentId())
                .providerEventId(po.getProviderEventId())
                .eventFingerprint(po.getEventFingerprint())
                .trackStatus(po.getTrackStatus())
                .description(po.getDescription())
                .location(po.getLocation())
                .occurredAt(po.getOccurredAt())
                .receivedAt(po.getReceivedAt())
                .rawPayload(po.getRawPayload())
                .build();
    }
}
