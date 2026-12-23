package com.kemall.account.account.application.dto;

/**
 * 资金命令入参（充值 / 扣款 / 冻结 / 退款；核销与解冻用 {@link FreezeSettleCommand}）。
 *
 * <p>幂等键由调用方通过 {@code Idempotency-Key} 请求头传入（控制器提取后填入本命令）；
 * {@code businessNo + businessEventNo} 是业务事件幂等键（uk_business_event），必填。</p>
 *
 * @param tenantId       租户 ID（消费者接口为调用方传入，仅作定位键，归属由强校验保证）
 * @param shopId         店铺 ID（非店铺维度为 0）
 * @param accountId      账户 ID
 * @param amount         发生额（最小货币单位，恒 &gt; 0）
 * @param currency       币种（须与账户币种一致）
 * @param businessType   业务类型（如 RECHARGE / ORDER / REFUND），空则用命令默认值
 * @param businessNo     业务单号（必填）
 * @param businessEventNo 业务事件号（必填，同账户同类型下唯一）
 * @param businessRefId  外部业务记录 ID（可空）
 * @param remark         备注（可空，不参与幂等指纹）
 * @param idempotencyKey 幂等键（控制器从 Idempotency-Key 头提取，必填）
 */
public record FundCommand(
        long tenantId,
        long shopId,
        long accountId,
        long amount,
        String currency,
        String businessType,
        String businessNo,
        String businessEventNo,
        Long businessRefId,
        String remark,
        String idempotencyKey
) {
}
