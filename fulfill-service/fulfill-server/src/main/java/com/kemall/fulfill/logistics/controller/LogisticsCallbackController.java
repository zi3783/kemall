package com.kemall.fulfill.logistics.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.result.Result;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;
import com.kemall.fulfill.logistics.application.dto.LogisticsCallbackCommand;
import com.kemall.fulfill.logistics.application.service.LogisticsTrackAppService;
import com.kemall.fulfill.logistics.domain.gateway.LogisticsProviderGateway;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
 * 物流服务商回调接口（无需登录，走签名校验）。
 *
 * <p>验签在写库前完成：{@code X-Logistics-Signature = hex(HMAC-SHA256(rawBody, secret))}。
 * 回调按 (carrier_code, provider_event_id) 幂等；SIGNED 节点由签收链路处理。</p>
 */
@Slf4j
@Tag(name = "物流回调")
@RestController
@RequestMapping("/v1/fulfill/logistics")
@RequiredArgsConstructor
public class LogisticsCallbackController {

    private final LogisticsProviderGateway logisticsProviderGateway;

    private final LogisticsTrackAppService logisticsTrackAppService;

    private final ObjectMapper objectMapper;

    @Operation(summary = "物流轨迹回调（HMAC-SHA256 验签，按事件幂等）")
    @PostMapping("/callback")
    public Result<Void> callback(
            @RequestHeader(value = "X-Logistics-Signature", required = false) String signature,
            @RequestBody String rawBody) {
        logisticsProviderGateway.verifyCallback(rawBody, signature);
        JsonNode payload = readJson(rawBody);
        logisticsTrackAppService.handleCallback(toCommand(payload, rawBody));
        return Result.success(null);
    }

    private JsonNode readJson(String rawBody) {
        try {
            JsonNode node = objectMapper.readTree(rawBody);
            if (node == null || !node.isObject()) {
                throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PAYLOAD_INVALID,
                        Map.of("rule", "payload must be a json object"));
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PAYLOAD_INVALID,
                    Map.of("rule", "payload is not valid json"));
        }
    }

    private LogisticsCallbackCommand toCommand(JsonNode payload, String rawBody) {
        return new LogisticsCallbackCommand(
                textOrNull(payload.path("carrierCode")),
                textOrNull(payload.path("trackingNo")),
                textOrNull(payload.path("providerEventId")),
                textOrNull(payload.path("trackStatus")),
                textOrNull(payload.path("trackDescription")),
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
            throw new FulfillBusinessException(FulfillErrorCode.LOGISTICS_PAYLOAD_INVALID,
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
