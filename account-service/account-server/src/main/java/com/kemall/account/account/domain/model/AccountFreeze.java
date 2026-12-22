package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 余额冻结记录（account_freeze）。
 *
 * <p>唯一键（tenant, shop, account, business_type, business_no）：同一业务单只能冻结一次；
 * 三笔交易号（freeze / capture / release）各自唯一，防止一笔交易被多个冻结引用。
 * V1 仅支持全额核销或全额解冻，终态不可复用。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountFreeze {

    private Long id;

    private long tenantId;

    private long shopId;

    private long accountId;

    private String freezeNo;

    private String businessType;

    private String businessNo;

    /** 冻结金额（最小货币单位，恒 &gt; 0） */
    private long amount;

    private String currency;

    private FreezeStatus status;

    private Long freezeTransactionId;

    private Long captureTransactionId;

    private Long releaseTransactionId;

    private LocalDateTime expiredAt;

    private LocalDateTime capturedAt;

    private LocalDateTime releasedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isFrozen() {
        return status != null && status.isFrozen();
    }

    public Money money() {
        return Money.of(amount, currency);
    }

    /**
     * 仅冻结中记录可核销/解冻（终态复用一律拒绝）。
     */
    public void assertOperable() {
        if (!isFrozen()) {
            throw new AccountBusinessException(AccountErrorCode.FREEZE_STATUS_INVALID,
                    Map.of("freezeNo", String.valueOf(freezeNo),
                            "status", status == null ? null : String.valueOf(status.code())));
        }
    }
}
