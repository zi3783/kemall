package com.kemall.marketing.activity.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageResult;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import com.kemall.marketing.activity.application.command.CreateActivityCommand;
import com.kemall.marketing.activity.application.command.RuleItem;
import com.kemall.marketing.activity.application.command.SaveRuleCommand;
import com.kemall.marketing.activity.application.command.SaveScopeCommand;
import com.kemall.marketing.activity.application.command.ScopeItem;
import com.kemall.marketing.activity.application.command.UpdateActivityCommand;
import com.kemall.marketing.activity.application.dto.ActivityDetailResp;
import com.kemall.marketing.activity.application.dto.ActivityResp;
import com.kemall.marketing.activity.application.dto.RulePreviewResp;
import com.kemall.marketing.activity.application.dto.RuleResp;
import com.kemall.marketing.activity.application.dto.ScopeResp;
import com.kemall.marketing.activity.domain.model.Activity;
import com.kemall.marketing.activity.domain.model.ActivityRule;
import com.kemall.marketing.activity.domain.model.ActivityScope;
import com.kemall.marketing.activity.domain.model.ActivityStatus;
import com.kemall.marketing.activity.domain.model.ActivityType;
import com.kemall.marketing.activity.domain.model.ActivityVersion;
import com.kemall.marketing.activity.domain.model.ActivityVersionStatus;
import com.kemall.marketing.activity.domain.model.IncludeFlag;
import com.kemall.marketing.activity.domain.model.RuleType;
import com.kemall.marketing.activity.domain.model.ScopeType;
import com.kemall.marketing.activity.domain.repository.ActivityQuery;
import com.kemall.marketing.activity.domain.repository.ActivityRepository;
import com.kemall.marketing.activity.domain.repository.ActivityRuleRepository;
import com.kemall.marketing.activity.domain.repository.ActivityScopeRepository;
import com.kemall.marketing.activity.domain.repository.ActivityVersionRepository;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 营销活动应用服务。
 *
 * <p>作用域：租户级活动 shopId=0，店铺级活动 shopId=登录店铺 ID。
 * 平台级活动后续扩展。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityAppService {

    private final ActivityRepository activityRepository;
    private final ActivityVersionRepository versionRepository;
    private final ActivityRuleRepository ruleRepository;
    private final ActivityScopeRepository scopeRepository;

    // ==================== 1. 创建活动 ====================

    /**
     * 创建 DRAFT 活动，同时创建 v1 DRAFT 版本。
     */
    @Transactional(rollbackFor = Exception.class)
    public ActivityResp createActivity(CreateActivityCommand cmd) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        // 时间校验
        if (cmd.getEndAt().isBefore(cmd.getStartAt()) || cmd.getEndAt().isEqual(cmd.getStartAt())) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_TIME_INVALID);
        }

        // 名称同作用域唯一性校验
        long nameCount = activityRepository.count(new ActivityQuery(tenantId, shopId, null, null, cmd.getActivityName()));
        if (nameCount > 0) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NAME_DUPLICATE,
                    Map.of("activityName", cmd.getActivityName()));
        }

        long activityId = IdWorker.getId();
        String activityNo = "ACT" + activityId;

        Activity activity = Activity.builder()
                .id(activityId)
                .tenantId(tenantId)
                .shopId(shopId)
                .activityNo(activityNo)
                .activityName(cmd.getActivityName())
                .activityType(cmd.getActivityType())
                .ruleVersion(0)
                .startAt(cmd.getStartAt())
                .endAt(cmd.getEndAt())
                .stackable(cmd.isStackable())
                .status(ActivityStatus.DRAFT)
                .description(cmd.getDescription())
                .build();
        activityRepository.save(activity);

        // 同时创建 v1 DRAFT 版本
        ActivityVersion version = ActivityVersion.builder()
                .tenantId(tenantId)
                .shopId(shopId)
                .activityId(activityId)
                .ruleVersion(1)
                .status(ActivityVersionStatus.DRAFT)
                .build();
        versionRepository.save(version);

        return toResp(activity);
    }

    // ==================== 2. 编辑活动 ====================

    /**
     * 编辑活动基础信息（仅 DRAFT 状态）。
     */
    @Transactional(rollbackFor = Exception.class)
    public ActivityResp updateActivity(String activityNo, UpdateActivityCommand cmd) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        Activity activity = activityRepository.findByActivityNoForUpdate(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND,
                        Map.of("activityNo", activityNo)));

        if (!activity.isDraft()) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_STATUS_INVALID,
                    Map.of("activityNo", activityNo, "currentStatus", activity.getStatus().name()));
        }

        if (cmd.getEndAt().isBefore(cmd.getStartAt()) || cmd.getEndAt().isEqual(cmd.getStartAt())) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_TIME_INVALID);
        }

        // 名称唯一性（排除自身）
        long nameCount = activityRepository.count(new ActivityQuery(tenantId, shopId, null, null, cmd.getActivityName()));
        if (nameCount > 0 && !cmd.getActivityName().equals(activity.getActivityName())) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NAME_DUPLICATE,
                    Map.of("activityName", cmd.getActivityName()));
        }

        activity.setActivityName(cmd.getActivityName());
        activity.setStartAt(cmd.getStartAt());
        activity.setEndAt(cmd.getEndAt());
        activity.setStackable(cmd.isStackable());
        activity.setDescription(cmd.getDescription());
        activityRepository.update(activity);

        return toResp(activity);
    }

    // ==================== 3. 版本创建（内部，由 saveRule 自动调用） ====================

    private void copyRulesAndScopes(long tenantId, long activityId, int fromVersion, int toVersion) {
        List<ActivityRule> sourceRules = ruleRepository.findByVersion(tenantId, activityId, fromVersion);
        if (sourceRules.isEmpty()) {
            return;
        }
        List<ActivityScope> sourceScopes = scopeRepository.findByVersion(tenantId, activityId, fromVersion);
        Map<Long, List<ActivityScope>> scopeByRule = sourceScopes.stream()
                .collect(Collectors.groupingBy(ActivityScope::getRuleId));

        List<ActivityRule> newRules = new ArrayList<>(sourceRules.size());
        List<ActivityScope> newScopes = new ArrayList<>();
        for (ActivityRule r : sourceRules) {
            ActivityRule newRule = ActivityRule.builder()
                    .tenantId(tenantId)
                    .shopId(r.getShopId())
                    .activityId(activityId)
                    .ruleVersion(toVersion)
                    .ruleType(r.getRuleType())
                    .thresholdAmount(r.getThresholdAmount())
                    .discountAmount(r.getDiscountAmount())
                    .discountRate(r.getDiscountRate())
                    .maxDiscountAmount(r.getMaxDiscountAmount())
                    .priority(r.getPriority())
                    .build();
            newRules.add(newRule);
            // 先保存规则以获取新 ruleId
        }
        ruleRepository.batchSave(newRules);

        for (int i = 0; i < sourceRules.size(); i++) {
            ActivityRule src = sourceRules.get(i);
            ActivityRule dst = newRules.get(i);
            List<ActivityScope> scopes = scopeByRule.getOrDefault(src.getId(), List.of());
            for (ActivityScope s : scopes) {
                newScopes.add(ActivityScope.builder()
                        .tenantId(tenantId)
                        .shopId(s.getShopId())
                        .activityId(activityId)
                        .ruleVersion(toVersion)
                        .ruleId(dst.getId())
                        .scopeType(s.getScopeType())
                        .targetId(s.getTargetId())
                        .include(s.isInclude())
                        .build());
            }
        }
        if (!newScopes.isEmpty()) {
            scopeRepository.batchSave(newScopes);
        }
    }

    // ==================== 4. 保存规则（自动处理版本） ====================

    /**
     * 保存规则（全量覆盖）。
     *
     * <p>自动判定版本：若当前存在 DRAFT 版本则覆盖其规则；若不存在（活动已发布），
     * 则新建 DRAFT 版本（rule_version = max + 1）后保存规则。已发布版本的 rule 不可变。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveRule(String activityNo, SaveRuleCommand cmd) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        // 锁活动行，防止并发创建多个 DRAFT 版本
        Activity activity = activityRepository.findByActivityNoForUpdate(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        // 查找或创建 DRAFT 版本
        ActivityVersion version = versionRepository.findDraftVersion(tenantId, activity.getId())
                .orElseGet(() -> {
                    ActivityVersion v = createDraftVersion(tenantId, shopId, activity.getId());
                    // 可选从旧版本复制规则与范围作为起点
                    if (cmd.getCopyFromVersion() != null && cmd.getCopyFromVersion() > 0) {
                        copyRulesAndScopes(tenantId, activity.getId(), cmd.getCopyFromVersion(), v.getRuleVersion());
                    }
                    return v;
                });

        int ruleVersion = version.getRuleVersion();

        // 校验规则参数
        for (RuleItem item : cmd.getRules()) {
            validateRule(item);
        }

        // 按 priority 排序后全量覆盖
        List<ActivityRule> rules = cmd.getRules().stream()
                .map(item -> ActivityRule.builder()
                        .tenantId(tenantId)
                        .shopId(shopId)
                        .activityId(activity.getId())
                        .ruleVersion(ruleVersion)
                        .ruleType(item.getRuleType())
                        .thresholdAmount(item.getThresholdAmount())
                        .discountAmount(item.getDiscountAmount())
                        .discountRate(item.getDiscountRate())
                        .maxDiscountAmount(item.getMaxDiscountAmount())
                        .priority(item.getPriority())
                        .build())
                .sorted(java.util.Comparator.comparingInt(ActivityRule::getPriority))
                .toList();

        ruleRepository.replaceByVersion(tenantId, activity.getId(), ruleVersion, rules);
    }

    /**
     * 创建新的 DRAFT 版本（rule_version = 当前最大版本号 + 1）。
     */
    private ActivityVersion createDraftVersion(long tenantId, long shopId, long activityId) {
        int newVersion = versionRepository.maxRuleVersion(tenantId, activityId) + 1;
        ActivityVersion version = ActivityVersion.builder()
                .tenantId(tenantId)
                .shopId(shopId)
                .activityId(activityId)
                .ruleVersion(newVersion)
                .status(ActivityVersionStatus.DRAFT)
                .build();
        versionRepository.save(version);
        return version;
    }

    private void validateRule(RuleItem item) {
        if (item.getRuleType() == RuleType.THRESHOLD_REDUCTION) {
            if (item.getDiscountAmount() <= 0) {
                throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_RULE_INVALID,
                        Map.of("reason", "满减规则优惠金额必须大于0"));
            }
            if (item.getDiscountRate() != 0) {
                throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_RULE_INVALID,
                        Map.of("reason", "满减规则折扣率必须为0"));
            }
        } else if (item.getRuleType() == RuleType.DISCOUNT) {
            if (item.getDiscountRate() <= 0 || item.getDiscountRate() >= 10000) {
                throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_RULE_INVALID,
                        Map.of("reason", "折扣率必须在1-9999之间"));
            }
            if (item.getDiscountAmount() != 0) {
                throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_RULE_INVALID,
                        Map.of("reason", "折扣规则优惠金额必须为0"));
            }
        }
    }

    // ==================== 5. 保存适用范围 ====================

    /**
     * 全量覆盖指定规则的适用范围（基于当前 DRAFT 版本）。
     *
     * <p>ruleId 必须属于当前 DRAFT 版本，已发布版本的 scope 不可变。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveScope(String activityNo, long ruleId, SaveScopeCommand cmd) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        Activity activity = activityRepository.findByActivityNo(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        ActivityVersion version = versionRepository.findDraftVersion(tenantId, activity.getId())
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_VERSION_NOT_FOUND,
                        Map.of("reason", "当前无草稿版本，请先保存规则")));

        // 校验 ruleId 属于当前 DRAFT 版本
        List<ActivityRule> draftRules = ruleRepository.findByVersion(tenantId, activity.getId(), version.getRuleVersion());
        boolean ruleBelongsToDraft = draftRules.stream().anyMatch(r -> r.getId().equals(ruleId));
        if (!ruleBelongsToDraft) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_RULE_NOT_FOUND,
                    Map.of("ruleId", String.valueOf(ruleId)));
        }

        // 校验范围
        for (ScopeItem item : cmd.getScopes()) {
            validateScope(item);
        }

        List<ActivityScope> scopes = cmd.getScopes().stream()
                .map(item -> ActivityScope.builder()
                        .tenantId(tenantId)
                        .shopId(shopId)
                        .activityId(activity.getId())
                        .ruleVersion(version.getRuleVersion())
                        .ruleId(ruleId)
                        .scopeType(item.getScopeType())
                        .targetId(item.getScopeType() == ScopeType.ALL_PRODUCTS ? 0L : item.getTargetId())
                        .include(item.getIncludeFlag() == IncludeFlag.INCLUDE)
                        .build())
                .toList();

        scopeRepository.replaceByRuleId(tenantId, ruleId, scopes);
    }

    private void validateScope(ScopeItem item) {
        if (item.getScopeType() == ScopeType.ALL_PRODUCTS) {
            if (item.getTargetId() != null && item.getTargetId() != 0L) {
                throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_SCOPE_INVALID,
                        Map.of("reason", "全部商品范围targetId必须为0"));
            }
        } else {
            if (item.getTargetId() == null || item.getTargetId() <= 0) {
                throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_SCOPE_INVALID,
                        Map.of("reason", "商品/分类/品牌范围targetId必须大于0"));
            }
        }
    }

    // ==================== 6. 规则预览校验 ====================

    /**
     * 预览当前 DRAFT 版本的规则配置完整性。
     */
    public RulePreviewResp previewRule(String activityNo) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        Activity activity = activityRepository.findByActivityNo(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        ActivityVersion version = versionRepository.findDraftVersion(tenantId, activity.getId())
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_VERSION_NOT_FOUND,
                        Map.of("reason", "当前无草稿版本，请先保存规则")));

        int ruleVersion = version.getRuleVersion();
        List<ActivityRule> rules = ruleRepository.findByVersion(tenantId, activity.getId(), ruleVersion);
        List<String> errors = new ArrayList<>();

        if (rules.isEmpty()) {
            errors.add("草稿版本下无任何规则");
        }

        // 每条规则必须至少有一个 scope
        List<ActivityScope> allScopes = scopeRepository.findByVersion(tenantId, activity.getId(), ruleVersion);
        Map<Long, List<ActivityScope>> scopeByRule = allScopes.stream()
                .collect(Collectors.groupingBy(ActivityScope::getRuleId));

        for (ActivityRule rule : rules) {
            List<ActivityScope> scopes = scopeByRule.get(rule.getId());
            if (scopes == null || scopes.isEmpty()) {
                errors.add("规则[id=" + rule.getId() + "]未配置适用范围");
            }
        }

        RulePreviewResp resp = new RulePreviewResp();
        resp.setValid(errors.isEmpty());
        resp.setErrors(errors);
        resp.setRuleCount(rules.size());
        return resp;
    }

    // ==================== 7. 发布活动 ====================

    /**
     * 发布当前 DRAFT 版本（事务内原子：旧版本 RETIRED → 当前版本 PUBLISHED → 活动 rule_version + 状态更新）。
     */
    @Transactional(rollbackFor = Exception.class)
    public ActivityResp publish(String activityNo) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);
        Long operatorId = user.getUserId();

        // 固定加锁顺序：activity → version
        Activity activity = activityRepository.findByActivityNoForUpdate(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        ActivityVersion version = versionRepository.findDraftVersion(tenantId, activity.getId())
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_VERSION_NOT_FOUND,
                        Map.of("reason", "当前无草稿版本，请先保存规则")));

        int ruleVersion = version.getRuleVersion();

        // 校验规则完整性
        RulePreviewResp preview = previewRule(activityNo);
        if (!preview.isValid()) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_RULE_NO_SCOPE,
                    Map.of("errors", String.join("; ", preview.getErrors())));
        }

        LocalDateTime now = LocalDateTime.now();

        // 旧 PUBLISHED 版本置 RETIRED
        versionRepository.retirePublished(tenantId, activity.getId(), now);

        // 当前版本置 PUBLISHED
        versionRepository.publish(tenantId, version.getId(), now, operatorId);

        // 活动状态按时间推进：now < startAt → PENDING，否则 → ACTIVE
        ActivityStatus targetStatus = now.isBefore(activity.getStartAt())
                ? ActivityStatus.PENDING : ActivityStatus.ACTIVE;
        activityRepository.publish(tenantId, shopId, activity.getId(), ruleVersion, targetStatus);
        activity.setRuleVersion(ruleVersion);
        activity.setStatus(targetStatus);

        return toResp(activity);
    }

    // ==================== 8. 暂停 / 恢复 ====================

    @Transactional(rollbackFor = Exception.class)
    public ActivityResp pause(String activityNo) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        Activity activity = activityRepository.findByActivityNo(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        activityRepository.updateStatus(tenantId, shopId, activity.getId(),
                ActivityStatus.PAUSED, ActivityStatus.PENDING, ActivityStatus.ACTIVE);
        activity.setStatus(ActivityStatus.PAUSED);
        return toResp(activity);
    }

    @Transactional(rollbackFor = Exception.class)
    public ActivityResp resume(String activityNo) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        Activity activity = activityRepository.findByActivityNo(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        // 按时间恢复：now < startAt → PENDING，否则 → ACTIVE
        ActivityStatus targetStatus = LocalDateTime.now().isBefore(activity.getStartAt())
                ? ActivityStatus.PENDING : ActivityStatus.ACTIVE;
        activityRepository.updateStatus(tenantId, shopId, activity.getId(),
                targetStatus, ActivityStatus.PAUSED);
        activity.setStatus(targetStatus);
        return toResp(activity);
    }

    // ==================== 9. 结束 / 取消 ====================

    @Transactional(rollbackFor = Exception.class)
    public ActivityResp end(String activityNo) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        Activity activity = activityRepository.findByActivityNo(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        activityRepository.updateStatus(tenantId, shopId, activity.getId(),
                ActivityStatus.ENDED,
                ActivityStatus.PENDING, ActivityStatus.ACTIVE, ActivityStatus.PAUSED);
        activity.setStatus(ActivityStatus.ENDED);
        return toResp(activity);
    }

    @Transactional(rollbackFor = Exception.class)
    public ActivityResp cancel(String activityNo) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        Activity activity = activityRepository.findByActivityNo(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        activityRepository.updateStatus(tenantId, shopId, activity.getId(),
                ActivityStatus.CANCELED,
                ActivityStatus.DRAFT, ActivityStatus.PENDING, ActivityStatus.ACTIVE, ActivityStatus.PAUSED);
        activity.setStatus(ActivityStatus.CANCELED);
        return toResp(activity);
    }

    // ==================== 10. 查询 ====================

    public PageResult<ActivityResp> page(ActivityType activityType, ActivityStatus status,
                                         String activityName, int page, int size) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        ActivityQuery query = new ActivityQuery(tenantId, shopId, activityType, status, activityName);
        long total = activityRepository.count(query);
        if (total == 0) {
            return PageResult.of(java.util.List.of(), 0, page, size);
        }
        int offset = (page - 1) * size;
        List<ActivityResp> list = activityRepository.page(query, offset, size)
                .stream()
                .map(this::toResp)
                .toList();
        return PageResult.of(list, total, page, size);
    }

    public ActivityDetailResp detail(String activityNo) {
        LoginUser user = UserContext.required();
        long tenantId = requiredTenantId(user);
        long shopId = resolveShopId(user);

        Activity activity = activityRepository.findByActivityNo(tenantId, shopId, activityNo)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND));

        ActivityDetailResp resp = toDetailResp(activity);

        // 加载当前发布版本的规则与范围
        if (activity.getRuleVersion() > 0) {
            List<ActivityRule> rules = ruleRepository.findByVersion(tenantId, activity.getId(), activity.getRuleVersion());
            List<ActivityScope> scopes = scopeRepository.findByVersion(tenantId, activity.getId(), activity.getRuleVersion());
            Map<Long, List<ActivityScope>> scopeByRule = scopes.stream()
                    .collect(Collectors.groupingBy(ActivityScope::getRuleId));
            resp.setRules(rules.stream()
                    .map(r -> toRuleResp(r, scopeByRule.getOrDefault(r.getId(), List.of())))
                    .toList());
        } else {
            resp.setRules(List.of());
        }

        return resp;
    }

    // ==================== 内部辅助 ====================

    private static long requiredTenantId(LoginUser user) {
        if (user.getTenantId() == null) {
            throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_NOT_FOUND,
                    Map.of("reason", "租户上下文缺失"));
        }
        return user.getTenantId();
    }

    private static long resolveShopId(LoginUser user) {
        // 租户空间 shopId=0；店铺空间取登录店铺 ID
        return user.getShopId() == null ? 0L : user.getShopId();
    }

    private ActivityResp toResp(Activity activity) {
        ActivityResp resp = new ActivityResp();
        resp.setId(activity.getId());
        resp.setActivityNo(activity.getActivityNo());
        resp.setActivityName(activity.getActivityName());
        resp.setActivityType(activity.getActivityType().code());
        resp.setRuleVersion(activity.getRuleVersion());
        resp.setStartAt(activity.getStartAt());
        resp.setEndAt(activity.getEndAt());
        resp.setStackable(activity.isStackable());
        resp.setStatus(activity.getStatus().code());
        resp.setDescription(activity.getDescription());
        resp.setCreatedAt(activity.getCreatedAt());
        return resp;
    }

    private ActivityDetailResp toDetailResp(Activity activity) {
        ActivityDetailResp resp = new ActivityDetailResp();
        resp.setId(activity.getId());
        resp.setActivityNo(activity.getActivityNo());
        resp.setActivityName(activity.getActivityName());
        resp.setActivityType(activity.getActivityType().code());
        resp.setRuleVersion(activity.getRuleVersion());
        resp.setStartAt(activity.getStartAt());
        resp.setEndAt(activity.getEndAt());
        resp.setStackable(activity.isStackable());
        resp.setStatus(activity.getStatus().code());
        resp.setDescription(activity.getDescription());
        resp.setCreatedAt(activity.getCreatedAt());
        resp.setUpdatedAt(activity.getUpdatedAt());
        return resp;
    }

    private RuleResp toRuleResp(ActivityRule rule, List<ActivityScope> scopes) {
        RuleResp resp = new RuleResp();
        resp.setRuleId(rule.getId());
        resp.setRuleType(rule.getRuleType().code());
        resp.setThresholdAmount(rule.getThresholdAmount());
        resp.setDiscountAmount(rule.getDiscountAmount());
        resp.setDiscountRate(rule.getDiscountRate());
        resp.setMaxDiscountAmount(rule.getMaxDiscountAmount());
        resp.setPriority(rule.getPriority());
        resp.setScopes(scopes.stream().map(this::toScopeResp).toList());
        return resp;
    }

    private ScopeResp toScopeResp(ActivityScope scope) {
        ScopeResp resp = new ScopeResp();
        resp.setScopeId(scope.getId());
        resp.setScopeType(scope.getScopeType().code());
        resp.setTargetId(scope.getTargetId());
        resp.setInclude(scope.isInclude());
        return resp;
    }
}
