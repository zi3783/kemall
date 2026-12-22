package com.kemall.trade.order.domain.model;

/**
 * 售后数量预留记录（after_sale_lock）。
 *
 * <p>同一售后单同一明细一条记录（uk_tenant_aftersale_item）：预留时累加
 * {@code trade_order_item.after_sale_locked_qty}，释放时减回并置已释放；
 * request_hash 用于同键异参裁决。</p>
 */
public class AfterSaleLock {

    /** 状态：占用中 */
    public static final int STATUS_LOCKED = 1;

    /** 状态：已释放 */
    public static final int STATUS_RELEASED = 2;

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private String orderNo;

    private Long orderItemId;

    private String aftersaleNo;

    private Long lockedQty;

    private Integer status;

    private String requestHash;

    private java.time.LocalDateTime lockedAt;

    private java.time.LocalDateTime releasedAt;

    private java.time.LocalDateTime createdAt;

    public static AfterSaleLock create(Long id, Long tenantId, Long shopId, Long orderId, String orderNo,
                                       Long orderItemId, String aftersaleNo, long lockedQty,
                                       String requestHash, java.time.LocalDateTime lockedAt) {
        AfterSaleLock lock = new AfterSaleLock();
        lock.id = id;
        lock.tenantId = tenantId;
        lock.shopId = shopId;
        lock.orderId = orderId;
        lock.orderNo = orderNo;
        lock.orderItemId = orderItemId;
        lock.aftersaleNo = aftersaleNo;
        lock.lockedQty = lockedQty;
        lock.status = STATUS_LOCKED;
        lock.requestHash = requestHash;
        lock.lockedAt = lockedAt;
        return lock;
    }

    public boolean isLocked() {
        return status != null && status == STATUS_LOCKED;
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public Long getShopId() {
        return shopId;
    }

    public Long getOrderId() {
        return orderId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public Long getOrderItemId() {
        return orderItemId;
    }

    public String getAftersaleNo() {
        return aftersaleNo;
    }

    public Long getLockedQty() {
        return lockedQty;
    }

    public Integer getStatus() {
        return status;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public java.time.LocalDateTime getLockedAt() {
        return lockedAt;
    }

    public java.time.LocalDateTime getReleasedAt() {
        return releasedAt;
    }

    public void markReleased(java.time.LocalDateTime releasedAt) {
        this.status = STATUS_RELEASED;
        this.releasedAt = releasedAt;
    }

    public void setCreatedAt(java.time.LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
