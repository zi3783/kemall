package com.kemall.aftersale.shipment.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 退货物流轨迹持久化对象（return_logistics_track）。
 *
 * <p>表无 created_at/updated_at 列，不继承 BasePO；received_at 由应用赋值。</p>
 */
@Data
@TableName("return_logistics_track")
public class ReturnLogisticsTrackPO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long returnShipmentId;

    private String providerEventId;

    private String eventFingerprint;

    private String trackStatus;

    private String description;

    private String location;

    private LocalDateTime occurredAt;

    private LocalDateTime receivedAt;

    private String rawPayload;
}
