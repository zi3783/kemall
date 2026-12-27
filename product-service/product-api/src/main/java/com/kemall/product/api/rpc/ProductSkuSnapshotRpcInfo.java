package com.kemall.product.api.rpc;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 商品 SKU 快照 RPC 传输对象。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductSkuSnapshotRpcInfo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long skuId;

    private Long spuId;

    /** SKU 所属租户 */
    private Long tenantId;

    /** SKU 所属店铺 */
    private Long shopId;

    private String skuName;

    /** SKU 规格 JSON 原文 */
    private String specJson;

    /** 售价，最小货币单位 */
    private Long salePrice;

    private String currency;

    /** 1 启用，0 禁用 */
    private Integer skuStatus;

    private String spuName;

    private String mainImage;

    /** 0 草稿，1 上架，2 下架；null 表示 SPU 不存在或已删除 */
    private Integer spuStatus;

    /** SPU 所属租户 */
    private Long spuTenantId;

    /** SPU 所属店铺 */
    private Long spuShopId;

    /** SPU 主类目（平台类目优先），营销计算匹配分类范围使用 */
    private Long categoryId;

    /** SPU 品牌，营销计算匹配品牌范围使用 */
    private Long brandId;

    /** 销售模式：1 普通销售（仅普通下单链路） 2 秒杀专供（仅秒杀链路） */
    private Integer saleMode;

    /** 销售模式：普通销售 */
    public static final int SALE_MODE_NORMAL = 1;

    /** 销售模式：秒杀专供 */
    public static final int SALE_MODE_SECKILL = 2;
}
