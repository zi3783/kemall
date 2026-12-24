package com.kemall.marketing.outbox.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.marketing.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * Outbox 消息 Mapper（本阶段仅写入，投递能力后续阶段接入）。
 */
@Mapper
public interface OutboxMessageMapper extends BaseMapper<OutboxMessagePO> {
}
