package com.kemall.account.outbox.application.service;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;
import com.kemall.account.outbox.controller.dto.OutboxFailedPageResp;
import com.kemall.account.outbox.controller.dto.OutboxMessageResp;
import com.kemall.account.outbox.domain.model.OutboxMessage;
import com.kemall.account.outbox.domain.model.OutboxStatus;
import com.kemall.account.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Outbox 排查应用服务：失败消息分页与人工重投。
 *
 * <p>失败消息（status=2）超过阈值的告警由定时任务输出；人工重投把消息重置为待投递
 * （retry_count 清零、next_retry_at=now）并触发提交后立即投递，失败原因保留在
 * last_error 供复盘。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxAdminAppService {

    /** 默认页大小 */
    private static final int DEFAULT_SIZE = 20;

    /** 页大小上限 */
    private static final int MAX_SIZE = 100;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger immediateTrigger;

    /**
     * 投递失败消息分页（id 倒序）。
     */
    public OutboxFailedPageResp pageFailed(Integer page, Integer size) {
        int pageNo = page == null || page < 1 ? 1 : page;
        int pageSize = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        long total = outboxRepository.countFailed();
        if (total == 0) {
            return new OutboxFailedPageResp(0L, pageNo, pageSize, List.of());
        }
        List<OutboxMessageResp> items = outboxRepository
                .pageFailed((pageNo - 1) * pageSize, pageSize).stream()
                .map(OutboxMessageResp::from)
                .toList();
        return new OutboxFailedPageResp(total, pageNo, pageSize, items);
    }

    /**
     * 人工重投（仅失败消息可重投）。
     */
    @Transactional(rollbackFor = Exception.class)
    public OutboxMessageResp retry(long id, Long operatorId) {
        OutboxMessage message = outboxRepository.findById(id)
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.OUTBOX_NOT_FOUND,
                        Map.of("outboxId", String.valueOf(id))));
        if (message.getStatus() != OutboxStatus.FAILED) {
            throw new AccountBusinessException(AccountErrorCode.OUTBOX_RETRY_INVALID,
                    Map.of("outboxId", String.valueOf(id),
                            "status", String.valueOf(message.getStatus().code())));
        }
        if (!outboxRepository.retryFailed(id, LocalDateTime.now())) {
            throw new AccountBusinessException(AccountErrorCode.OUTBOX_RETRY_INVALID,
                    Map.of("outboxId", String.valueOf(id), "rule", "已投递或已被他人重投"));
        }
        immediateTrigger.trigger();
        log.info("[ACCOUNT][OUTBOX][AUDIT] 人工重投 eventId={} type={} operatorId={} 原失败原因={}",
                message.getEventId(), message.getEventType(), operatorId, message.getLastError());
        return outboxRepository.findById(id).map(OutboxMessageResp::from)
                .orElseThrow(() -> new AccountBusinessException(AccountErrorCode.OUTBOX_NOT_FOUND,
                        Map.of("outboxId", String.valueOf(id))));
    }
}
