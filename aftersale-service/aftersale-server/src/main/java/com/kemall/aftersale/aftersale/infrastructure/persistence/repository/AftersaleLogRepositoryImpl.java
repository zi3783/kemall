package com.kemall.aftersale.aftersale.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.aftersale.aftersale.domain.model.AftersaleLog;
import com.kemall.aftersale.aftersale.domain.repository.AftersaleLogRepository;
import com.kemall.aftersale.aftersale.infrastructure.persistence.entity.AftersaleLogPO;
import com.kemall.aftersale.aftersale.infrastructure.persistence.mapper.AftersaleLogMapper;
import com.kemall.aftersale.operation.domain.model.OperatorType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后日志仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AftersaleLogRepositoryImpl implements AftersaleLogRepository {

    private final AftersaleLogMapper logMapper;

    @Override
    public void save(AftersaleLog log) {
        AftersaleLogPO po = new AftersaleLogPO();
        po.setId(log.getId() == null ? IdWorker.getId() : log.getId());
        po.setTenantId(log.getTenantId());
        po.setShopId(log.getShopId());
        po.setAftersaleId(log.getAftersaleId());
        po.setFromStatus(log.getFromStatus());
        po.setToStatus(log.getToStatus());
        po.setOperationType(log.getOperationType());
        po.setOperatorType(log.getOperatorType() == null ? null : log.getOperatorType().code());
        po.setOperatorId(log.getOperatorId());
        po.setRemark(log.getRemark());
        po.setCreatedAt(log.getCreatedAt() == null ? LocalDateTime.now() : log.getCreatedAt());
        logMapper.insert(po);
        log.setId(po.getId());
    }

    @Override
    public List<AftersaleLog> findByAftersale(long tenantId, long shopId, long aftersaleId) {
        return logMapper.selectList(new LambdaQueryWrapper<AftersaleLogPO>()
                        .eq(AftersaleLogPO::getTenantId, tenantId)
                        .eq(AftersaleLogPO::getShopId, shopId)
                        .eq(AftersaleLogPO::getAftersaleId, aftersaleId)
                        .orderByAsc(AftersaleLogPO::getCreatedAt)
                        .orderByAsc(AftersaleLogPO::getId))
                .stream().map(po -> AftersaleLog.builder()
                        .id(po.getId())
                        .tenantId(po.getTenantId())
                        .shopId(po.getShopId())
                        .aftersaleId(po.getAftersaleId())
                        .fromStatus(po.getFromStatus())
                        .toStatus(po.getToStatus())
                        .operationType(po.getOperationType())
                        .operatorType(OperatorType.fromCode(po.getOperatorType()))
                        .operatorId(po.getOperatorId())
                        .remark(po.getRemark())
                        .createdAt(po.getCreatedAt())
                        .build())
                .toList();
    }
}
