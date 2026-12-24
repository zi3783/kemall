package com.kemall.marketing.activity.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 活动版本持久化对象（activity_version）。已发布版本数据不可变。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("activity_version")
public class ActivityVersionPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long activityId;

    private Integer ruleVersion;

    /** 0编辑中 1已发布 2已废弃 */
    private Integer status;

    /** 发布时完整规则快照（JSON） */
    private String versionSnapshot;

    private LocalDateTime publishedAt;

    private Long publishedBy;

    private LocalDateTime retiredAt;
}
