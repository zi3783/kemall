package com.kemall.iam.api.rpc;

import com.kemall.iam.api.rpc.dto.ShopTenancyRpcInfo;

/**
 * 租户归属 RPC 契约（Dubbo）。
 *
 * <p>面向内部微服务的只读基础数据查询。调用方（如库存服务）透传的可能是
 * 消费者 token（无权限码），故本契约不做方法级权限校验，仅暴露内网 Dubbo 端口。</p>
 */
public interface IamTenancyRpcService {

    /**
     * 查询店铺-租户归属与状态。
     *
     * @param shopId 店铺 ID
     * @return 归属信息；店铺不存在返回 null
     */
    ShopTenancyRpcInfo getShopTenancy(long shopId);
}
