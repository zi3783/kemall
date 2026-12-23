package com.kemall.common.contract.consumer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 消费者空间上下文契约（Redis JSON 存储，IAM 写侧与下游读侧共用）。
 * <p>
 * Redis key：{@code iam:consumer:space:{sessionId}}（见
 * {@link com.kemall.common.contract.constant.IamSessionKeys#CONSUMER_SPACE_PREFIX}）。
 * 与管理员工作空间协议完全独立：不进入 JWT claims，仅存 Redis。
 * <p>
 * 失效语义：上下文与会话一一关联，会话过期或被撤销后上下文即不可用；
 * 读取方必须先校验 {@code iam:session:{sessionId}} 存在且未撤销（fail-close）。
 * <p>
 * JSON 约定：时间字段序列化为 {@code yyyy-MM-dd HH:mm:ss}；
 * tenantName/shopName 为切换时刻快照，非实时值。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsumerSpaceContext implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 关联会话 ID */
    private String sessionId;

    /** 登录用户 ID（sys_user.id） */
    private Long userId;

    /** 消费者 ID（customer.id） */
    private Long customerId;

    /** 租户 ID */
    private Long tenantId;

    /** 店铺 ID */
    private Long shopId;

    /** 租户名称（切换时快照） */
    private String tenantName;

    /** 店铺名称（切换时快照） */
    private String shopName;

    /** 切换时间 */
    private LocalDateTime switchedAt;
}
