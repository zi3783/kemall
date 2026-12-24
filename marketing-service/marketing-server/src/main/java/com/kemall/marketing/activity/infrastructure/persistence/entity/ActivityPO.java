package com.kemall.marketing.activity.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 营销活动主表持久化对象（marketing_activity）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("marketing_activity")
public class ActivityPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private String activityNo;

    private String activityName;

    /** 1满减 2折扣 */
    private Integer activityType;

    /** 当前发布规则版本，0表示尚未发布 */
    private Integer ruleVersion;

    private LocalDateTime startAt;

    private LocalDateTime endAt;

    /** 0否 1是 */
    private Integer stackable;

    /** 0草稿 1待开始 2进行中 3暂停 4结束 5取消 */
    private Integer status;

    private String description;
}
