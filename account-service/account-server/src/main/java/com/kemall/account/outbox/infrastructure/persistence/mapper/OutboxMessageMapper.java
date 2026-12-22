package com.kemall.account.outbox.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * Outbox Mapper。
 *
 * <p>投递扫描与状态回写 SQL 随 Outbox 投递能力（第 5 阶段）补齐。</p>
 */
@Mapper
public interface OutboxMessageMapper extends BaseMapper<OutboxMessagePO> {
}
