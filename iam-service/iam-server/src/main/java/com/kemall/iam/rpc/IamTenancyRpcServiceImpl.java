package com.kemall.iam.rpc;

import com.kemall.iam.api.rpc.IamTenancyRpcService;
import com.kemall.iam.api.rpc.dto.ShopTenancyRpcInfo;
import com.kemall.iam.tenancy.domain.model.Shop;
import com.kemall.iam.tenancy.domain.model.Tenant;
import com.kemall.iam.tenancy.domain.repository.ShopRepository;
import com.kemall.iam.tenancy.domain.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

/**
 * 租户归属 RPC Provider。
 *
 * <p>只读基础数据查询，供内部服务（如库存服务）校验调用方传入的
 * shopId↔tenantId 归属关系。不加方法级权限：调用方透传的可能是
 * 消费者 token（无权限码），安全性由内网 Dubbo 端口与只读语义保证。</p>
 */
@DubboService
@RequiredArgsConstructor
public class IamTenancyRpcServiceImpl implements IamTenancyRpcService {

    private final ShopRepository shopRepository;

    private final TenantRepository tenantRepository;

    @Override
    public ShopTenancyRpcInfo getShopTenancy(long shopId) {
        Shop shop = shopRepository.findById(shopId).orElse(null);
        if (shop == null) {
            return null;
        }
        Tenant tenant = shop.getTenantId() == null ? null
                : tenantRepository.findById(shop.getTenantId()).orElse(null);
        return ShopTenancyRpcInfo.builder()
                .shopId(shop.getId())
                .tenantId(shop.getTenantId())
                .shopStatus(shop.getStatus())
                .tenantStatus(tenant == null ? null : tenant.getStatus())
                .build();
    }
}
