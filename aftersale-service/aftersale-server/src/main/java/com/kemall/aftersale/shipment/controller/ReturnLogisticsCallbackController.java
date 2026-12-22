package com.kemall.aftersale.shipment.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.shipment.application.dto.ReturnLogisticsCallbackCommand;
import com.kemall.aftersale.shipment.application.service.ReturnLogisticsAppService;
import com.kemall.aftersale.shipment.domain.gateway.ReturnLogisticsProviderGateway;
import com.kemall.common.contract.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Map;

/**
 * 退货物流服务商回调接口（无需登录，走 HMAC 签名校验）。
 *
 * <p>验签在写库前完成：{@code X-Logistics-Signature = hex(HMAC-SHA256(rawBody, secret))}。
 * 轨迹按 (provider_event_id / event_fingerprint) 双幂等去重；SIGNED 节点触发
 * 包裹签收与售后单 50→60 推进。</p>
 */
@Tag(name = "退货物流回调")
@RestController
@RequestMapping("/v1/aftersale/logistics")
@RequiredArgsConstructor
public class ReturnLogisticsCallbackController {

    private final ReturnLogisticsProviderGateway returnLogisticsProviderGateway;

    private final ReturnLogisticsAppService returnLogisticsAppService;

    private final ObjectMapper objectMapper;

    @Operation(summary = "退货物流轨迹回调（HMAC-SHA256 验签，按事件幂等）")
    @PostMapping("/callback")
    public Result<Void> callback(
            @RequestHeader(value = "X-Logistics-Signature", required = false) String signature,
            @RequestBody String rawBody) {
        returnLogisticsProviderGateway.verifyCallback(rawBody, signature);
        JsonNode payload = readJson(rawBody);
        returnLogisticsAppService.handleCallback(toCommand(payload, rawBody));
        return Result.success(null);
    }

    private JsonNode readJson(String rawBody) {
        try {
            JsonNode node = objectMapper.readTree(rawBody);
            if (node == null || !node.isObject()) {
                throw new AftersaleBusinessException(AftersaleErrorCode.LOGISTICS_PAYLOAD_INVALID,
                        Map.of("rule", "payload must be a json object"));
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.LOGISTICS_PAYLOAD_INVALID,
                    Map.of("rule", "payload is not valid json"));
        }
    }

    private ReturnLogisticsCallbackCommand toCommand(JsonNode payload, String rawBody) {
        return new ReturnLogisticsCallbackCommand(
                textOrNull(payload.path("carrierCode")),
                textOrNull(payload.path("trackingNo")),
                textOrNull(payload.path("providerEventId")),
                textOrNull(payload.path("trackStatus")),
                textOrNull(payload.path("description")),
                textOrNull(payload.path("location")),
                occurredAt(payload.path("occurredAt")),
                rawBody);
    }

    /**
     * 发生时间：支持 ISO-8601 文本或毫秒时间戳，缺省由应用层补当前时间。
     */
    private LocalDateTime occurredAt(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull() || node.isEmpty()) {
            return null;
        }
        if (node.isNumber()) {
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(node.asLong()), ZoneId.systemDefault());
        }
        String text = node.asText();
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new AftersaleBusinessException(AftersaleErrorCode.LOGISTICS_PAYLOAD_INVALID,
                    Map.of("field", "occurredAt"));
        }
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value;
    }
}
