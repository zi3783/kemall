package com.kemall.pay.payment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.pay.payment.infrastructure.persistence.entity.PaymentAttemptPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 支付执行尝试 Mapper。
 */
@Mapper
public interface PaymentAttemptMapper extends BaseMapper<PaymentAttemptPO> {

    @Select("""
            SELECT * FROM payment_attempt
            WHERE tenant_id = #{tenantId} AND payment_id = #{paymentId} AND attempt_no = #{attemptNo}
            """)
    PaymentAttemptPO selectByAttemptNo(@Param("tenantId") long tenantId,
                                       @Param("paymentId") long paymentId,
                                       @Param("attemptNo") int attemptNo);

    @Select("""
            SELECT MAX(attempt_no) FROM payment_attempt WHERE payment_id = #{paymentId}
            """)
    Integer selectMaxAttemptNo(@Param("paymentId") long paymentId);

    /**
     * 查找支付单下「待执行(0)/处理中(1)」的 attempt，FOR UPDATE 锁住行确保唯一性。
     */
    @Select("""
            SELECT * FROM payment_attempt
            WHERE payment_id = #{paymentId} AND status IN (0, 1)
            ORDER BY attempt_no ASC LIMIT 1
            FOR UPDATE
            """)
    PaymentAttemptPO selectPendingOrProcessingForUpdate(@Param("paymentId") long paymentId);

    /**
     * 查找支付单下最新一条 attempt（attempt_no 倒序），FOR UPDATE。
     */
    @Select("""
            SELECT * FROM payment_attempt
            WHERE payment_id = #{paymentId}
            ORDER BY attempt_no DESC LIMIT 1
            FOR UPDATE
            """)
    PaymentAttemptPO selectLatestForUpdate(@Param("paymentId") long paymentId);

    /**
     * 查找支付单下最近一次成功的 attempt（status=2）。
     */
    @Select("""
            SELECT * FROM payment_attempt
            WHERE payment_id = #{paymentId} AND status = 2
            ORDER BY attempt_no DESC LIMIT 1
            """)
    PaymentAttemptPO selectSuccessByPaymentId(@Param("paymentId") long paymentId);

    /**
     * 按 attempt_id 锁定读（执行路径串行化）。
     */
    @Select("""
            SELECT * FROM payment_attempt WHERE id = #{attemptId} FOR UPDATE
            """)
    PaymentAttemptPO selectByIdForUpdate(@Param("attemptId") long attemptId);
}
