package com.kemall.pay.payment.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.pay.payment.infrastructure.persistence.entity.PaymentPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 支付单 Mapper。
 */
@Mapper
public interface PaymentMapper extends BaseMapper<PaymentPO> {

    @Select("SELECT * FROM payment WHERE payment_no = #{paymentNo}")
    PaymentPO selectByPaymentNo(@Param("paymentNo") String paymentNo);

    /**
     * 锁定读支付单（关闭路径串行化）。
     */
    @Select("SELECT * FROM payment WHERE payment_no = #{paymentNo} FOR UPDATE")
    PaymentPO selectByPaymentNoForUpdate(@Param("paymentNo") String paymentNo);

    /**
     * 按订单锁定读（uk_tenant_order）：无匹配行时会在该唯一索引区间上加锁，
     * 与并发创建的 INSERT 互相阻塞，从而保证「先查无 → 后插入」的可见性顺序确定。
     */
    @Select("SELECT * FROM payment WHERE tenant_id = #{tenantId} AND order_id = #{orderId} FOR UPDATE")
    PaymentPO selectByOrderForUpdate(@Param("tenantId") long tenantId, @Param("orderId") long orderId);
}
