package com.kemall.seckill.security;

/**
 * 管理端权限码（四段式，与 IAM 权限定义保持一致）：
 * {@code seckill:{tenant|shop}:{resource}:{action}}。
 */
public final class SeckillPermissionCodes {

    /** 资源：秒杀活动 */
    public static final String RESOURCE_ACTIVITY = "activity";

    /** 资源：秒杀商品配额 */
    public static final String RESOURCE_SKU = "sku";

    public static final String ACTION_CREATE = "create";

    public static final String ACTION_UPDATE = "update";

    public static final String ACTION_LIST = "list";

    public static final String ACTION_DETAIL = "detail";

    public static final String ACTION_PUBLISH = "publish";

    public static final String ACTION_CANCEL = "cancel";

    private SeckillPermissionCodes() {
    }
}
