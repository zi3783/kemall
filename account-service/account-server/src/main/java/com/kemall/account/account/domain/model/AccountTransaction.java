package com.kemall.account.account.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 资金交易（account_transaction）。
 *
 * <p>一笔交易对应一笔余额变动，金额恒为正（方向由 {@link TransactionType} 表达）。
 * 业务幂等由唯一键（tenant, shop, account, business_type, business_event_no,
 * transaction_type）保证：同一业务事件在同一账户同一交易类型下只能记账一次。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountTransaction {

    private Long id;

    private long tenantId;

    private long shopId;

    private long accountId;

    private String transactionNo;

    private TransactionType transactionType;

    /** 发生额（最小货币单位，恒 &gt; 0） */
    private long amount;

    private String currency;

    /** 业务类型：PAYMENT / REFUND / RECHARGE / ADJUSTMENT 等 */
    private String businessType;

    /** 外部业务单号 */
    private String businessNo;

    /** 业务事件号（同账户同类型下唯一，如退款事件 ID） */
    private String businessEventNo;

    /** 外部业务记录 ID */
    private Long businessRefId;

    /** 关联交易 ID（如核销/解冻关联冻结交易） */
    private Long relatedTransactionId;

    private TransactionStatus status;

    private String remark;

    private LocalDateTime occurredAt;

    private LocalDateTime createdAt;

    public Money money() {
        return Money.of(amount, currency);
    }

    public boolean isSuccess() {
        return status != null && status.isSuccess();
    }
}
