package com.kemall.account.account.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.account.infrastructure.persistence.entity.AccountOperationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 资金命令幂等记录 Mapper。
 *
 * <p>接管与结论写入均为原子条件更新：并发同键请求只有一个能抢到接管，
 * 失败结论绝不覆盖已成功结论（否则该键永久无法重放）。</p>
 */
@Mapper
public interface AccountOperationMapper extends BaseMapper<AccountOperationPO> {

    /**
     * 按幂等键查询（uk_operation_idempotency）：同键裁决入口。
     */
    @Select("""
            SELECT * FROM account_operation
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId}
              AND account_id = #{accountId} AND operation_type = #{operationType}
              AND idempotency_key = #{idempotencyKey}
            """)
    AccountOperationPO findByIdempotencyKey(@Param("tenantId") long tenantId,
                                            @Param("shopId") long shopId,
                                            @Param("accountId") long accountId,
                                            @Param("operationType") int operationType,
                                            @Param("idempotencyKey") String idempotencyKey);

    /**
     * 按幂等键查最近一条操作（不含命令类型，用于结果查询接口；
     * 命中 uk_operation_idempotency 前缀索引）。
     */
    @Select("""
            SELECT * FROM account_operation
            WHERE tenant_id = #{tenantId} AND shop_id = #{shopId} AND account_id = #{accountId}
              AND idempotency_key = #{idempotencyKey}
            ORDER BY created_at DESC, id DESC
            LIMIT 1
            """)
    AccountOperationPO findLatestByKey(@Param("tenantId") long tenantId,
                                       @Param("shopId") long shopId,
                                       @Param("accountId") long accountId,
                                       @Param("idempotencyKey") String idempotencyKey);

    /**
     * 接管崩溃遗留的处理中占位：刷新 created_at 作为接管租约
     * （表无租约列，处理中记录的 created_at 即最近一次认领时间）。
     *
     * @param staleBefore 早于该时间视为超时无人持有时可接管
     * @return 1 抢到接管；0 已被其他请求接管或已出结论
     */
    @Update("""
            UPDATE account_operation
            SET created_at = #{now}
            WHERE id = #{id} AND status = 0 AND created_at <= #{staleBefore}
            """)
    int tryTakeover(@Param("id") long id,
                    @Param("staleBefore") LocalDateTime staleBefore,
                    @Param("now") LocalDateTime now);

    /**
     * 明确失败记录的同键重试占位（失败结论已出，可立即重新认领）。
     *
     * @return 1 抢到重试权；0 已被其他请求接管
     */
    @Update("""
            UPDATE account_operation
            SET created_at = #{now}
            WHERE id = #{id} AND status = 2
            """)
    int tryResumeFailed(@Param("id") long id, @Param("now") LocalDateTime now);

    /**
     * 标记成功（无条件写入；接管重试最终成功允许 失败→成功）。
     */
    @Update("""
            UPDATE account_operation
            SET status = 1, transaction_id = #{transactionId}, result_code = #{resultCode},
                result_message = #{resultMessage}, result_payload = #{resultPayload},
                completed_at = #{completedAt}
            WHERE id = #{id}
            """)
    int markSuccess(@Param("id") long id,
                    @Param("transactionId") Long transactionId,
                    @Param("resultCode") String resultCode,
                    @Param("resultMessage") String resultMessage,
                    @Param("resultPayload") String resultPayload,
                    @Param("completedAt") LocalDateTime completedAt);

    /**
     * 标记明确失败（仅 处理中→失败）：并发赢家已写成功结论时空转，绝不覆盖成功。
     */
    @Update("""
            UPDATE account_operation
            SET status = 2, result_code = #{resultCode}, result_message = #{resultMessage},
                completed_at = #{completedAt}
            WHERE id = #{id} AND status = 0
            """)
    int markFailedIfProcessing(@Param("id") long id,
                               @Param("resultCode") String resultCode,
                               @Param("resultMessage") String resultMessage,
                               @Param("completedAt") LocalDateTime completedAt);
}
