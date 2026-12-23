package com.kemall.iam.api.dto.customer;

import com.kemall.iam.api.enums.CustomerSpaceType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 消费者空间上下文信息。
 * <p>
 * spaceType=NONE 时其余字段为空；spaceType=SHOP 时携带完整上下文。
 * tenantName/shopName 为切换时刻快照。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerSpaceContextInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 空间类型：NONE / SHOP */
    private CustomerSpaceType spaceType;

    /** 消费者 ID（customer.id） */
    private Long customerId;

    /** 登录用户 ID */
    private Long userId;

    /** 租户 ID */
    private Long tenantId;

    /** 租户名称（快照） */
    private String tenantName;

    /** 店铺 ID */
    private Long shopId;

    /** 店铺名称（快照） */
    private String shopName;

    /** 切换时间 */
    private LocalDateTime switchedAt;

    public static CustomerSpaceContextInfo none() {
        return CustomerSpaceContextInfo.builder()
                .spaceType(CustomerSpaceType.NONE)
                .build();
    }
}
