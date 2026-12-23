package com.kemall.iam.api.dto.customer;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.io.Serializable;

/**
 * 消费者切换租户/店铺空间请求。
 * <p>
 * 消费者空间固定为店铺级（tenantId + shopId），与管理员工作空间协议无关；
 * 准入仅校验营业状态（租户正常未过期 + 店铺启用），不要求买家成员关系。
 */
@Data
public class CustomerSpaceSwitchRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "租户 ID 不能为空")
    @Positive(message = "租户 ID 必须大于 0")
    private Long tenantId;

    @NotNull(message = "店铺 ID 不能为空")
    @Positive(message = "店铺 ID 必须大于 0")
    private Long shopId;
}
