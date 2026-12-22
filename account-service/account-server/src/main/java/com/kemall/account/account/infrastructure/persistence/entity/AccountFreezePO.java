package com.kemall.account.account.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 余额冻结记录持久化对象（account_freeze）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("account_freeze")
public class AccountFreezePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long accountId;

    private String freezeNo;

    private String businessType;

    private String businessNo;

    private Long amount;

    private String currency;

    /** 1冻结中 2已核销 3已解冻 */
    private Integer status;

    private Long freezeTransactionId;

    private Long captureTransactionId;

    private Long releaseTransactionId;

    private LocalDateTime expiredAt;

    private LocalDateTime capturedAt;

    private LocalDateTime releasedAt;
}
