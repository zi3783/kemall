package com.kemall.trade.order.domain.model;

import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;

import java.util.Map;

/**
 * 订单收货地址快照（order_receiver）。
 *
 * <p>下单时固化，后续发货一律使用该快照，禁止读取用户当前默认地址。
 * 与订单 1:1（uk_tenant_order）。</p>
 */
public class OrderReceiver {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private String receiverName;

    private String receiverPhone;

    private String country;

    private String state;

    private String city;

    private String district;

    private String address;

    private String postalCode;

    public static OrderReceiver create(Long id, Long tenantId, Long shopId, Long orderId,
                                       String receiverName, String receiverPhone,
                                       String country, String state, String city, String district,
                                       String address, String postalCode) {
        requireText(receiverName, "receiverName");
        requireText(receiverPhone, "receiverPhone");
        requireText(address, "address");
        OrderReceiver receiver = new OrderReceiver();
        receiver.id = id;
        receiver.tenantId = tenantId;
        receiver.shopId = shopId;
        receiver.orderId = orderId;
        receiver.receiverName = receiverName.trim();
        receiver.receiverPhone = receiverPhone.trim();
        receiver.country = country;
        receiver.state = state;
        receiver.city = city;
        receiver.district = district;
        receiver.address = address.trim();
        receiver.postalCode = postalCode;
        return receiver;
    }

    public static OrderReceiver restore(Long id, Long tenantId, Long shopId, Long orderId,
                                        String receiverName, String receiverPhone,
                                        String country, String state, String city, String district,
                                        String address, String postalCode) {
        OrderReceiver receiver = new OrderReceiver();
        receiver.id = id;
        receiver.tenantId = tenantId;
        receiver.shopId = shopId;
        receiver.orderId = orderId;
        receiver.receiverName = receiverName;
        receiver.receiverPhone = receiverPhone;
        receiver.country = country;
        receiver.state = state;
        receiver.city = city;
        receiver.district = district;
        receiver.address = address;
        receiver.postalCode = postalCode;
        return receiver;
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_RECEIVER_REQUIRED,
                    Map.of("field", field));
        }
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

    public String getReceiverName() {
        return receiverName;
    }

    public String getReceiverPhone() {
        return receiverPhone;
    }

    public String getCountry() {
        return country;
    }

    public String getState() {
        return state;
    }

    public String getCity() {
        return city;
    }

    public String getDistrict() {
        return district;
    }

    public String getAddress() {
        return address;
    }

    public String getPostalCode() {
        return postalCode;
    }
}
