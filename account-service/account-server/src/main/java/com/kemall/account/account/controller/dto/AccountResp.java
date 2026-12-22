package com.kemall.account.account.controller.dto;

import com.kemall.account.account.domain.model.Account;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 账户视图（开户结果 / 详情 / 列表项共用）。
 */
public record AccountResp(

        @Schema(description = "账户 ID")
        Long accountId,

        @Schema(description = "账户号（AC + 雪花 ID）")
        String accountNo,

        @Schema(description = "租户 ID（平台账户为 0）")
        long tenantId,

        @Schema(description = "店铺 ID（非店铺维度账户为 0）")
        long shopId,

        @Schema(description = "归属类型：1用户 2店铺 3租户 4平台")
        int ownerType,

        @Schema(description = "归属主体 ID（平台账户为 0）")
        long ownerId,

        @Schema(description = "账户类型：1余额 2保证金 3结算")
        int accountType,

        @Schema(description = "币种")
        String currency,

        @Schema(description = "状态：1正常 2冻结 3已关闭")
        int status,

        @Schema(description = "可用余额（最小货币单位）")
        long availableBalance,

        @Schema(description = "冻结余额（最小货币单位）")
        long frozenBalance,

        @Schema(description = "总余额 = 可用 + 冻结")
        long totalBalance,

        @Schema(description = "累计收入")
        long totalIncome,

        @Schema(description = "累计支出")
        long totalExpense,

        @Schema(description = "乐观锁版本（即事件 aggregate_version）")
        long version,

        @Schema(description = "开户时间")
        LocalDateTime openedAt,

        @Schema(description = "关闭时间（未关闭为空）")
        LocalDateTime closedAt,

        @Schema(description = "创建时间")
        LocalDateTime createdAt
) {

    public static AccountResp from(Account account) {
        return new AccountResp(account.getId(), account.getAccountNo(), account.getTenantId(),
                account.getShopId(), account.getOwnerType().code(), account.getOwnerId(),
                account.getAccountType().code(), account.getCurrency(), account.getStatus().code(),
                account.getAvailableBalance(), account.getFrozenBalance(), account.getTotalBalance(),
                account.getTotalIncome(), account.getTotalExpense(), account.getVersion(),
                account.getOpenedAt(), account.getClosedAt(), account.getCreatedAt());
    }
}
