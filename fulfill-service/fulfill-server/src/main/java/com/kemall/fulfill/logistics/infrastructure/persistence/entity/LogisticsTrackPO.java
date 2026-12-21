package com.kemall.fulfill.logistics.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物流轨迹 PO（logistics_track）。
 *
 * <p>该表只有 created_at（无 updated_at），因此不继承 BasePO，避免自动填充写入不存在的列。</p>
 */
@Data
@TableName("logistics_track")
public class LogisticsTrackPO {

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long shipmentId;

    private String carrierCode;

    private String trackingNo;

    private String providerEventId;

    private String trackStatus;

    private String trackDescription;

    private String location;

    private LocalDateTime occurredAt;

    private LocalDateTime receivedAt;

    /** 1物流回调 2主动查询 3人工录入 */
    private Integer sourceType;

    /** 服务商原始报文（JSON） */
    private String rawPayload;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
