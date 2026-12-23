package com.kemall.account.account.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.account.account.application.dto.FundCommand;
import com.kemall.account.account.application.service.AccountFundCommandAppService;
import com.kemall.account.account.application.support.AccountOwnershipGuard;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 支付退款结果事件消费者（pay 服务 Outbox 投递，余额退款入账的唯一入口）。
 *
 * <p>事件契约（{@code pay-order-refund-result}，余额退款新增字段）：
 * {@code {"refundNo":"RF...","tradeRefundNo":"TR...","tenantId":1,"accountId":123,
 * "providerType":"ACCOUNT","paymentMethod":"BALANCE","refundStatus":2,
 * "refundAmount":9900,"currency":"CNY",...}}。</p>
 *
 * <p>处理规则：</p>
 * <ul>
 *   <li>仅 {@code providerType=ACCOUNT} 且 {@code refundStatus=2}（退款成功）才入账：
 *       Pay 侧已确认通道退款成功，本服务只做余额回补；</li>
 *   <li>幂等：businessEventNo = refundNo（uk_business_event）+ account_operation
 *       幂等键 "REFUND:" + refundNo，重复投递自动重放，不重复入账；</li>
 *   <li>归属：accountId 来自 Pay 冻结成功回执链路（服务间可信数据），
 *       仅按 tenantId 校验账户租户匹配（requireTenantScoped）；</li>
 *   <li>失败语义：业务拒绝（幂等冲突 / 归属不符 / 金额越界等不可重试）记日志后 ack，
 *       基础设施失败（DB 不可用等）不 ack 交由容器重投。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayRefundResultConsumer {

    public static final String TOPIC = "pay-order-refund-result";

    /** 余额退款通道类型（pay 服务 AccountFundGateway 通道标识） */
    public static final String PROVIDER_TYPE_ACCOUNT = "ACCOUNT";

    /** 退款成功状态码（pay_db.refund.status，2 = SUCCESS） */
    private static final int REFUND_STATUS_SUCCESS = 2;

    /** 消费者用户账户维度：非店铺维度 shopId 固定为 0 */
    private static final long SHOP_ID_CONSUMER = 0L;

    private final AccountFundCommandAppService fundCommandAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        String providerType = payload.path("providerType").asText();
        int refundStatus = payload.path("refundStatus").asInt(-1);
        if (!PROVIDER_TYPE_ACCOUNT.equals(providerType) || refundStatus != REFUND_STATUS_SUCCESS) {
            // 非余额通道 / 未成功的退款事件：与账户无关，直接提交位点
            acknowledgment.acknowledge();
            return;
        }

        String refundNo = payload.path("refundNo").asText();
        long tenantId = payload.path("tenantId").asLong();
        long accountId = payload.path("accountId").asLong();
        long refundAmount = payload.path("refundAmount").asLong();
        String currency = payload.path("currency").asText();
        if (refundNo.isBlank() || tenantId <= 0 || accountId <= 0 || refundAmount <= 0
                || currency.isBlank()) {
            log.warn("[ACCOUNT][KAFKA] 余额退款事件缺少入账要素，忽略 refundNo={} offset={}",
                    refundNo, record.offset());
            acknowledgment.acknowledge();
            return;
        }

        String tradeRefundNo = payload.path("tradeRefundNo").asText();
        FundCommand cmd = new FundCommand(tenantId, SHOP_ID_CONSUMER, accountId, refundAmount,
                currency, "REFUND", refundNo, refundNo, null,
                "余额退款入账 " + tradeRefundNo, "REFUND:" + refundNo);
        try {
            fundCommandAppService.refund(cmd,
                    account -> AccountOwnershipGuard.requireTenantScoped(account, tenantId));
        } catch (AccountBusinessException e) {
            // 不可重试的业务拒绝：提交位点，避免毒消息反复消费
            log.error("[ACCOUNT][KAFKA] 余额退款入账被拒绝 refundNo={} accountId={} code={} msg={}",
                    refundNo, accountId, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
            return;
        }
        acknowledgment.acknowledge();
        log.info("[ACCOUNT][KAFKA] 余额退款入账完成 refundNo={} accountId={} amount={} {}",
                refundNo, accountId, refundAmount, currency);
    }
}
