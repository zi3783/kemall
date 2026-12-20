package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.domain.model.FulfillmentReceiver;
import lombok.Builder;
import lombok.Data;

/**
 * 收货地址快照响应。
 */
@Data
@Builder
public class FulfillmentReceiverResp {

    private String receiverName;

    private String receiverPhone;

    private String country;

    private String state;

    private String city;

    private String district;

    private String address;

    private String postalCode;

    public static FulfillmentReceiverResp from(FulfillmentReceiver receiver) {
        if (receiver == null) {
            return null;
        }
        return FulfillmentReceiverResp.builder()
                .receiverName(receiver.receiverName())
                .receiverPhone(receiver.receiverPhone())
                .country(receiver.country())
                .state(receiver.state())
                .city(receiver.city())
                .district(receiver.district())
                .address(receiver.address())
                .postalCode(receiver.postalCode())
                .build();
    }
}
