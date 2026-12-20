package com.kemall.fulfill.fulfillment.domain.model;

/**
 * 履约单收货地址快照（fulfillment_order_receiver）。
 *
 * <p>创建履约单时从交易订单已支付事件载荷固化；发货时只读本快照，
 * 不回查用户当前默认地址。</p>
 */
public record FulfillmentReceiver(Long id,
                                  Long tenantId,
                                  Long shopId,
                                  Long fulfillmentOrderId,
                                  Long orderId,
                                  String receiverName,
                                  String receiverPhone,
                                  String country,
                                  String state,
                                  String city,
                                  String district,
                                  String address,
                                  String postalCode) {

    /**
     * 新建快照（未落库，id / fulfillmentOrderId 在聚合落库时补齐）。
     */
    public static FulfillmentReceiver create(Long tenantId, Long shopId, Long orderId,
                                             String receiverName, String receiverPhone, String country,
                                             String state, String city, String district,
                                             String address, String postalCode) {
        return new FulfillmentReceiver(null, tenantId, shopId, null, orderId, receiverName,
                receiverPhone, country, state, city, district, address, postalCode);
    }

    /**
     * 落库前补齐主键与履约单归属。
     */
    public FulfillmentReceiver attach(Long id, Long fulfillmentOrderId) {
        return new FulfillmentReceiver(id, tenantId, shopId, fulfillmentOrderId, orderId, receiverName,
                receiverPhone, country, state, city, district, address, postalCode);
    }
}
