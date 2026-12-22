package com.kemall.account.account.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 账户主表持久化对象（account）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("account")
public class AccountPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private String accountNo;

    /** 1用户 2店铺 3租户 4平台 */
    private Integer ownerType;

    private Long ownerId;

    /** 1余额 2保证金 3结算 */
    private Integer accountType;

    /** ISO 4217 三位大写 */
    private String currency;

    /** 1正常 2冻结 3已关闭 */
    private Integer status;

    private Long availableBalance;

    private Long frozenBalance;

    private Long totalBalance;

    private Long totalIncome;

    private Long totalExpense;

    /** 乐观锁版本（同时作为 Outbox aggregate_version） */
    @Version
    private Long version;

    private LocalDateTime openedAt;

    private LocalDateTime closedAt;
}
