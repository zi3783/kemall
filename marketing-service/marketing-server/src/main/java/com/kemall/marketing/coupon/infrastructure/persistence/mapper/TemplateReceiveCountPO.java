package com.kemall.marketing.coupon.infrastructure.persistence.mapper;

import lombok.Data;

/**
 * 模板维度领取数量统计结果。
 */
@Data
public class TemplateReceiveCountPO {

    private Long templateId;

    private Integer total;
}
