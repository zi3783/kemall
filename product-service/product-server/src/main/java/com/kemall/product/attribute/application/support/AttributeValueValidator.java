package com.kemall.product.attribute.application.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.product.api.dto.attribute.AttributeOption;
import com.kemall.product.api.enums.AttributeInputType;
import com.kemall.product.attribute.domain.exception.AttributeBusinessException;
import com.kemall.product.attribute.domain.exception.AttributeErrorCode;
import com.kemall.product.attribute.domain.model.Attribute;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 属性值类型校验与 JSON 序列化。
 */
@Component
@RequiredArgsConstructor
public class AttributeValueValidator {

    private static final int TEXT_MAX_LENGTH = 512;

    private final ObjectMapper objectMapper;

    /**
     * 按属性类型校验值并返回 JSON 原文。
     */
    public String validateAndSerialize(Attribute attribute, Object value) {
        AttributeInputType type = AttributeInputType.fromCode(attribute.getInputType());
        if (type == null) {
            throw typeInvalid(attribute, value);
        }
        Map<String, Object> context = Map.of("attributeId", attribute.getId(), "value", String.valueOf(value));
        switch (type) {
            case TEXT -> {
                if (!(value instanceof String text) || text.isBlank() || text.length() > TEXT_MAX_LENGTH) {
                    throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_TYPE_INVALID, context);
                }
            }
            case NUMBER -> {
                if (!(value instanceof Number)) {
                    throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_TYPE_INVALID, context);
                }
            }
            case BOOLEAN -> {
                if (!(value instanceof Boolean)) {
                    throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_TYPE_INVALID, context);
                }
            }
            case SELECT -> {
                if (!(value instanceof String selected)) {
                    throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_TYPE_INVALID, context);
                }
                if (!optionValues(attribute).contains(selected)) {
                    throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_OPTION_INVALID, context);
                }
            }
            case MULTI_SELECT -> {
                if (!(value instanceof List<?> list)) {
                    throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_TYPE_INVALID, context);
                }
                if (list.isEmpty()) {
                    throw new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_OPTION_INVALID, context);
                }
                Set<String> allowed = optionValues(attribute);
                Set<String> seen = new HashSet<>();
                for (Object item : list) {
                    if (!(item instanceof String selected)) {
                        throw new AttributeBusinessException(
                                AttributeErrorCode.SPU_ATTRIBUTE_VALUE_TYPE_INVALID, context);
                    }
                    if (!allowed.contains(selected) || !seen.add(selected)) {
                        throw new AttributeBusinessException(
                                AttributeErrorCode.SPU_ATTRIBUTE_VALUE_OPTION_INVALID, context);
                    }
                }
            }
            default -> throw typeInvalid(attribute, value);
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("属性值序列化失败", e);
        }
    }

    /** 将 JSON 原文还原为接口输出对象。 */
    public Object parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("属性值解析失败", e);
        }
    }

    private Set<String> optionValues(Attribute attribute) {
        List<AttributeOption> options = attribute.getOptions();
        if (options == null || options.isEmpty()) {
            return Set.of();
        }
        List<String> values = new ArrayList<>();
        for (AttributeOption option : options) {
            if (option.getValue() != null) {
                values.add(option.getValue());
            }
        }
        return Set.copyOf(values);
    }

    private AttributeBusinessException typeInvalid(Attribute attribute, Object value) {
        return new AttributeBusinessException(AttributeErrorCode.SPU_ATTRIBUTE_VALUE_TYPE_INVALID,
                Map.of("attributeId", attribute.getId(), "value", String.valueOf(value)));
    }
}
