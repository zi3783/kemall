package com.kemall.pay.payment.infrastructure.persistence.repository;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;
import com.kemall.pay.payment.domain.model.Payment;
import com.kemall.pay.payment.domain.repository.PaymentRepository;
import com.kemall.pay.payment.infrastructure.persistence.entity.PaymentPO;
import com.kemall.pay.payment.infrastructure.persistence.mapper.PaymentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;

/**
 * 支付单仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class PaymentRepositoryImpl implements PaymentRepository {

    private final PaymentMapper paymentMapper;

    @Override
    public void save(Payment payment) {
        paymentMapper.insert(toPO(payment));
    }

    @Override
    public void update(Payment payment) {
        // @Version 乐观锁：updateById 自动追加 version 条件并递增
        int rows = paymentMapper.updateById(toPO(payment));
        if (rows == 0) {
            throw new PayBusinessException(PayErrorCode.PAY_CONCURRENT_MODIFIED,
                    Map.of("paymentNo", String.valueOf(payment.getPaymentNo())));
        }
    }

    @Override
    public Optional<Payment> findByPaymentNo(String paymentNo) {
        return Optional.ofNullable(paymentMapper.selectByPaymentNo(paymentNo)).map(this::toDomain);
    }

    @Override
    public Optional<Payment> findByPaymentNoForUpdate(String paymentNo) {
        return Optional.ofNullable(paymentMapper.selectByPaymentNoForUpdate(paymentNo)).map(this::toDomain);
    }

    @Override
    public Optional<Payment> findByOrderForUpdate(long tenantId, long orderId) {
        return Optional.ofNullable(paymentMapper.selectByOrderForUpdate(tenantId, orderId)).map(this::toDomain);
    }

    private PaymentPO toPO(Payment payment) {
        PaymentPO po = new PaymentPO();
        po.setId(payment.getId());
        po.setTenantId(payment.getTenantId());
        po.setPaymentNo(payment.getPaymentNo());
        po.setOrderId(payment.getOrderId());
        po.setOrderNo(payment.getOrderNo());
        po.setPaymentMethod(payment.getPaymentMethod());
        po.setCurrency(payment.getCurrency());
        po.setAmount(payment.getAmount());
        po.setPaidAmount(payment.getPaidAmount());
        po.setRefundingAmount(payment.getRefundingAmount());
        po.setRefundedAmount(payment.getRefundedAmount());
        po.setStatus(payment.getStatus() == null ? null : payment.getStatus().code());
        po.setPaidAt(payment.getPaidAt());
        po.setClosedAt(payment.getClosedAt());
        po.setRemark(payment.getRemark());
        po.setVersion(payment.getVersion());
        return po;
    }

    private Payment toDomain(PaymentPO po) {
        Payment payment = Payment.restore(po.getId(), po.getTenantId(), po.getPaymentNo(), po.getOrderId(),
                po.getOrderNo(), po.getPaymentMethod(), po.getCurrency(), po.getAmount(), po.getPaidAmount(),
                po.getRefundingAmount(), po.getRefundedAmount(), po.getStatus(), po.getPaidAt(),
                po.getClosedAt(), po.getRemark(), po.getVersion());
        payment.setCreatedAt(po.getCreatedAt());
        payment.setUpdatedAt(po.getUpdatedAt());
        return payment;
    }
}
