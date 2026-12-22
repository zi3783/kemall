package com.kemall.account.account.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kemall.account.account.infrastructure.persistence.entity.AccountOperationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 资金命令幂等记录 Mapper。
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
}
