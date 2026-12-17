package com.kemall.pay.payment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.pay.payment.infrastructure.persistence.entity.IdempotencyRecordPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 幂等记录 Mapper。
 */
@Mapper
public interface IdempotencyRecordMapper extends BaseMapper<IdempotencyRecordPO> {

    /**
     * 锁定读（FOR UPDATE）：读取最新已提交状态，不受可重复读快照影响。
     */
    @Select("""
            SELECT * FROM idempotency_record
            WHERE tenant_id = #{tenantId} AND operation = #{operation} AND idempotency_key = #{idempotencyKey}
            FOR UPDATE
            """)
    IdempotencyRecordPO selectForUpdate(@Param("tenantId") long tenantId,
                                        @Param("operation") String operation,
                                        @Param("idempotencyKey") String idempotencyKey);
}
