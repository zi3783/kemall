package com.kemall.marketing.coupon.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 优惠券操作幂等记录持久化对象（coupon_operation）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("coupon_operation")
public class CouponOperationPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long couponId;

    /** 1锁定 2核销 3释放 4撤销 */
    private Integer operationType;

    private String idempotencyKey;

    /** 请求内容 SHA-256，64 位十六进制 */
    private String requestHash;

    private String orderNo;

    /** 1用户 2商家 3系统 4平台管理员 */
    private Integer operatorType;

    private Long operatorId;

    /** 0处理中 1成功 2失败 */
    private Integer status;

    private String resultJson;

    private String errorCode;

    private String errorMessage;

    private LocalDateTime processingStartedAt;

    private LocalDateTime completedAt;
}
