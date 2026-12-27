package com.kemall.pay.payment.infrastructure.persistence.repository;

import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;
import com.kemall.pay.payment.domain.model.Refund;
import com.kemall.pay.payment.domain.repository.RefundRepository;
import com.kemall.pay.payment.infrastructure.persistence.entity.RefundPO;
import com.kemall.pay.payment.infrastructure.persistence.mapper.RefundMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;

/**
 * 退款单仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class RefundRepositoryImpl implements RefundRepository {

    private final RefundMapper refundMapper;

    @Override
    public void save(Refund refund) {
        refundMapper.insert(toPO(refund));
    }

    @Override
    public void update(Refund refund) {
        int rows = refundMapper.updateById(toPO(refund));
        if (rows == 0) {
            throw new PayBusinessException(PayErrorCode.PAY_CONCURRENT_MODIFIED,
                    Map.of("refundNo", String.valueOf(refund.getRefundNo())));
        }
    }

    @Override
    public Optional<Refund> findByRefundNo(String refundNo) {
        return Optional.ofNullable(refundMapper.selectByRefundNo(refundNo)).map(this::toDomain);
    }

    @Override
    public Optional<Refund> findByRefundNoForUpdate(String refundNo) {
        return Optional.ofNullable(refundMapper.selectByRefundNoForUpdate(refundNo)).map(this::toDomain);
    }

    @Override
    public Optional<Refund> findByIdForUpdate(long refundId) {
        return Optional.ofNullable(refundMapper.selectByIdForUpdate(refundId)).map(this::toDomain);
    }

    @Override
    public Optional<Refund> findByTradeRefundOrder(long tenantId, long tradeRefundOrderId) {
        return Optional.ofNullable(refundMapper.selectByTradeRefundOrder(tenantId, tradeRefundOrderId))
                .map(this::toDomain);
    }

    @Override
    public java.util.List<Refund> findByStatus(int status, int limit) {
        return refundMapper.selectByStatus(status, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<Refund> findByTradeRefundOrderForUpdate(long tenantId, long tradeRefundOrderId) {
        return Optional.ofNullable(refundMapper.selectByTradeRefundOrderForUpdate(tenantId, tradeRefundOrderId))
                .map(this::toDomain);
    }

    private RefundPO toPO(Refund refund) {
        RefundPO po = new RefundPO();
        po.setId(refund.getId());
        po.setTenantId(refund.getTenantId());
        po.setRefundNo(refund.getRefundNo());
        po.setTradeRefundOrderId(refund.getTradeRefundOrderId());
        po.setTradeRefundNo(refund.getTradeRefundNo());
        po.setPaymentId(refund.getPaymentId());
        po.setPaymentNo(refund.getPaymentNo());
        po.setCurrency(refund.getCurrency());
        po.setRefundAmount(refund.getRefundAmount());
        po.setStatus(refund.getStatus() == null ? null : refund.getStatus().code());
        po.setSuccessAt(refund.getSuccessAt());
        po.setRemark(refund.getRemark());
        po.setVersion(refund.getVersion());
        return po;
    }

    private Refund toDomain(RefundPO po) {
        Refund refund = Refund.restore(po.getId(), po.getTenantId(), po.getRefundNo(),
                po.getTradeRefundOrderId(), po.getTradeRefundNo(), po.getPaymentId(), po.getPaymentNo(),
                po.getCurrency(), po.getRefundAmount(), po.getStatus(), po.getSuccessAt(),
                po.getRemark(), po.getVersion());
        refund.setCreatedAt(po.getCreatedAt());
        refund.setUpdatedAt(po.getUpdatedAt());
        return refund;
    }
}
