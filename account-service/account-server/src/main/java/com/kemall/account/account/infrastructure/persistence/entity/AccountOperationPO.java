package com.kemall.account.account.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 资金命令幂等记录持久化对象（account_operation）。
 *
 * <p>表无 updated_at 列，不继承 BasePO；id 与 createdAt 手动填充。</p>
 */
@Data
@TableName("account_operation")
public class AccountOperationPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long accountId;

    /** 1入金 2出金 3冻结 4核销 5解冻 6退款 7调整 */
    private Integer operationType;

    private String idempotencyKey;

    private String requestHash;

    /** 0处理中 1成功 2失败 */
    private Integer status;

    private Long transactionId;

    private String resultCode;

    private String resultMessage;

    /** 结果快照（JSON） */
    private String resultPayload;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    private LocalDateTime completedAt;
}
