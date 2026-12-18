package com.kemall.pay.payment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.pay.payment.infrastructure.persistence.entity.RefundAttemptPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 退款执行尝试 Mapper。
 */
@Mapper
public interface RefundAttemptMapper extends BaseMapper<RefundAttemptPO> {

    @Select("""
            SELECT * FROM refund_attempt
            WHERE refund_id = #{refundId} AND attempt_no = #{attemptNo}
            """)
    RefundAttemptPO selectByAttemptNo(@Param("refundId") long refundId,
                                      @Param("attemptNo") int attemptNo);

    @Select("SELECT * FROM refund_attempt WHERE id = #{attemptId} FOR UPDATE")
    RefundAttemptPO selectByIdForUpdate(@Param("attemptId") long attemptId);

    @Select("SELECT MAX(attempt_no) FROM refund_attempt WHERE refund_id = #{refundId}")
    Integer selectMaxAttemptNo(@Param("refundId") long refundId);

    @Select("""
            SELECT * FROM refund_attempt
            WHERE refund_id = #{refundId} AND status IN (0, 1)
            ORDER BY attempt_no ASC LIMIT 1
            FOR UPDATE
            """)
    RefundAttemptPO selectPendingOrProcessingForUpdate(@Param("refundId") long refundId);
}
