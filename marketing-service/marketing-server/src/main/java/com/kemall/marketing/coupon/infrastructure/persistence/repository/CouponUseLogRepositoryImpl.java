package com.kemall.marketing.coupon.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.coupon.domain.model.CouponUseLog;
import com.kemall.marketing.coupon.domain.repository.CouponUseLogRepository;
import com.kemall.marketing.coupon.infrastructure.persistence.entity.CouponUseLogPO;
import com.kemall.marketing.coupon.infrastructure.persistence.mapper.CouponUseLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * 优惠券操作审计日志仓储实现（append-only）。
 */
@Repository
@RequiredArgsConstructor
public class CouponUseLogRepositoryImpl implements CouponUseLogRepository {

    private final CouponUseLogMapper mapper;

    @Override
    public void save(CouponUseLog log) {
        CouponUseLogPO po = new CouponUseLogPO();
        po.setId(log.getId() == null ? IdWorker.getId() : log.getId());
        po.setTenantId(log.getTenantId());
        po.setCouponId(log.getCouponId());
        po.setOperationId(log.getOperationId());
        po.setOrderNo(log.getOrderNo());
        po.setActionType(log.getActionType() == null ? null : log.getActionType().code());
        po.setBeforeStatus(log.getBeforeStatus() == null ? null : log.getBeforeStatus().code());
        po.setAfterStatus(log.getAfterStatus() == null ? null : log.getAfterStatus().code());
        po.setOperatorType(log.getOperatorType() == null ? null : log.getOperatorType().code());
        po.setOperatorId(log.getOperatorId());
        po.setRemark(log.getRemark());
        mapper.insert(po);
        log.setId(po.getId());
    }
}
