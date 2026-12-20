package com.kemall.trade.order.application.dto;

import lombok.Data;

/**
 * 收货地址入参（下单命令 / 请求共用）。
 *
 * <p>收货人、电话、详细地址必填；国家/省州/城市/区县/邮编可选。</p>
 */
@Data
public class ReceiverInfo {

    private String receiverName;

    private String receiverPhone;

    private String country;

    private String state;

    private String city;

    private String district;

    private String address;

    private String postalCode;
}
