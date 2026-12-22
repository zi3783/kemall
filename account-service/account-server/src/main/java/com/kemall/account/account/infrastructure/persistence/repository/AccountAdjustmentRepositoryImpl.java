package com.kemall.account.account.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.account.domain.model.AccountAdjustment;
import com.kemall.account.account.domain.model.AdjustmentStatus;
import com.kemall.account.account.domain.model.AdjustmentType;
import com.kemall.account.account.domain.repository.AccountAdjustmentRepository;
import com.kemall.account.account.infrastructure.persistence.entity.AccountAdjustmentPO;
import com.kemall.account.account.infrastructure.persistence.mapper.AccountAdjustmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 手工调整单仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class AccountAdjustmentRepositoryImpl implements AccountAdjustmentRepository {

    private final AccountAdjustmentMapper adjustmentMapper;

    @Override
    public void save(AccountAdjustment adjustment) {
        AccountAdjustmentPO po = toPO(adjustment);
        po.setId(adjustment.getId() == null ? IdWorker.getId() : adjustment.getId());
        adjustmentMapper.insert(po);
        adjustment.setId(po.getId());
    }

    @Override
    public void update(AccountAdjustment adjustment) {
        adjustmentMapper.updateById(toPO(adjustment));
    }

    @Override
    public Optional<AccountAdjustment> findById(long tenantId, long shopId, long id) {
        return Optional.ofNullable(toDomain(adjustmentMapper.selectOne(
                new LambdaQueryWrapper<AccountAdjustmentPO>()
                        .eq(AccountAdjustmentPO::getTenantId, tenantId)
                        .eq(AccountAdjustmentPO::getShopId, shopId)
                        .eq(AccountAdjustmentPO::getId, id))));
    }

    @Override
    public Optional<AccountAdjustment> findByIdForUpdate(long tenantId, long shopId, long id) {
        return Optional.ofNullable(toDomain(
                adjustmentMapper.findByIdForUpdate(tenantId, shopId, id)));
    }

    @Override
    public Optional<AccountAdjustment> findByAdjustmentNo(long tenantId, String adjustmentNo) {
        return Optional.ofNullable(toDomain(
                adjustmentMapper.findByAdjustmentNo(tenantId, adjustmentNo)));
    }

    @Override
    public List<AccountAdjustment> listByAccount(long tenantId, long shopId, long accountId,
                                                 AdjustmentStatus status, int limit) {
        return adjustmentMapper.listByAccount(tenantId, shopId, accountId,
                        status == null ? null : status.code(), limit).stream()
                .map(this::toDomain)
                .toList();
    }

    // ------------------------------------------------------------------
    // 映射
    // ------------------------------------------------------------------

    private AccountAdjustmentPO toPO(AccountAdjustment adjustment) {
        AccountAdjustmentPO po = new AccountAdjustmentPO();
        po.setId(adjustment.getId());
        po.setTenantId(adjustment.getTenantId());
        po.setShopId(adjustment.getShopId());
        po.setAccountId(adjustment.getAccountId());
        po.setAdjustmentNo(adjustment.getAdjustmentNo());
        po.setAdjustmentType(adjustment.getAdjustmentType() == null
                ? null : adjustment.getAdjustmentType().code());
        po.setAmount(adjustment.getAmount());
        po.setReasonCode(adjustment.getReasonCode());
        po.setReasonDesc(adjustment.getReasonDesc());
        po.setStatus(adjustment.getStatus() == null ? null : adjustment.getStatus().code());
        po.setApplicantId(adjustment.getApplicantId());
        po.setApproverId(adjustment.getApproverId());
        po.setApprovalRemark(adjustment.getApprovalRemark());
        po.setTransactionId(adjustment.getTransactionId());
        po.setAppliedAt(adjustment.getAppliedAt());
        po.setApprovedAt(adjustment.getApprovedAt());
        po.setExecutedAt(adjustment.getExecutedAt());
        po.setCreatedAt(adjustment.getCreatedAt());
        po.setUpdatedAt(adjustment.getUpdatedAt());
        return po;
    }

    private AccountAdjustment toDomain(AccountAdjustmentPO po) {
        if (po == null) {
            return null;
        }
        return AccountAdjustment.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .accountId(nz(po.getAccountId()))
                .adjustmentNo(po.getAdjustmentNo())
                .adjustmentType(AdjustmentType.fromCode(po.getAdjustmentType()))
                .amount(nz(po.getAmount()))
                .reasonCode(po.getReasonCode())
                .reasonDesc(po.getReasonDesc())
                .status(AdjustmentStatus.fromCode(po.getStatus()))
                .applicantId(nz(po.getApplicantId()))
                .approverId(po.getApproverId())
                .approvalRemark(po.getApprovalRemark())
                .transactionId(po.getTransactionId())
                .appliedAt(po.getAppliedAt())
                .approvedAt(po.getApprovedAt())
                .executedAt(po.getExecutedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
