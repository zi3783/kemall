package com.kemall.account.outbox.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.outbox.domain.model.OutboxMessage;
import com.kemall.account.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 账户事件 Outbox 写入器。
 *
 * <p>必须与业务写库处于同一本地事务（调用方 @Transactional 内调用），
 * 保证「业务落库 ⇔ 事件落库」原子性；投递由定时扫描/提交后立即投递完成。</p>
 */
@Component
@RequiredArgsConstructor
public class AccountOutboxWriter {

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger immediateTrigger;

    private final ObjectMapper objectMapper;

    /**
     * 写入一条账户事件。
     *
     * @param eventType        事件类型（见 {@link OutboxMessage} 常量）
     * @param eventId          全局唯一事件 ID（业务键拼接前缀，唯一键兜底防重复）
     * @param aggregateVersion 事件对应的账户版本（余额变动后 / 状态变更后）
     * @param payload          事件载荷对象（序列化为 JSON）
     */
    public void write(String eventType, String eventId, long tenantId, long shopId, long accountId,
                      long aggregateVersion, Object payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new AccountBusinessException(AccountErrorCode.OUTBOX_PAYLOAD_INVALID,
                    Map.of("eventType", eventType, "eventId", eventId));
        }
        outboxRepository.save(OutboxMessage.of(IdWorker.getId(), tenantId, shopId, eventId, accountId,
                aggregateVersion, eventType, json, LocalDateTime.now()));
        // 事务提交后立即投递（回滚则不投递；失败由定时扫描兜底）
        immediateTrigger.trigger();
    }
}
