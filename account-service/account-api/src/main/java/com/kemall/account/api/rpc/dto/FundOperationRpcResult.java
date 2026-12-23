package com.kemall.account.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 资金操作结果查询 RPC 结果（按幂等键最近一条操作记录）。
 *
 * <p>{@code resultPayload} 为该操作首次成功时的命令结果快照（JSON，
 * 结构对应 {@link FundRpcResult} 的成功字段集合），调用方自行反序列化；
 * 仅 status=SUCCESS 时有值。</p>
 */
@Data
public class FundOperationRpcResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 操作状态名称：SUCCESS / PROCESSING / FAILED；null 表示未找到操作记录 */
    private String status;

    /** 首次成功结果快照（JSON，仅 SUCCESS 时有值） */
    private String resultPayload;
}
