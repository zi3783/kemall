package com.kemall.product.category.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.common.contract.result.PageQuery;
import com.kemall.common.contract.result.PageResult;
import com.kemall.product.api.dto.category.CategoryInfo;
import com.kemall.product.api.dto.category.CategorySortItem;
import com.kemall.product.api.dto.category.CategoryTreeInfo;
import com.kemall.product.api.dto.category.CreateCategoryRequest;
import com.kemall.product.api.dto.category.SortCategoryRequest;
import com.kemall.product.api.dto.category.UpdateCategoryRequest;
import com.kemall.product.api.enums.CategoryStatus;
import com.kemall.product.category.application.support.CategoryScope;
import com.kemall.product.category.domain.exception.CategoryBusinessException;
import com.kemall.product.category.domain.exception.CategoryErrorCode;
import com.kemall.product.category.domain.exception.CategoryNotFoundException;
import com.kemall.product.category.domain.model.Category;
import com.kemall.product.category.domain.repository.CategoryRepository;
import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 分类应用服务：平台分类与商家分类共用，通过 {@link CategoryScope} 隔离数据。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CategoryAppService {

    private static final long ROOT_PARENT_ID = 0L;

    /** 根节点的路径前缀 */
    private static final String ROOT_PATH = "0/";

    private final CategoryRepository categoryRepository;

    private final SyncVersionRepository syncVersionRepository;

    public PageResult<CategoryInfo> page(CategoryScope scope, Long parentId, Integer status,
                                         String keyword, int page, int size) {
        validateStatus(status);
        PageQuery query = PageQuery.of(page, size);
        List<CategoryInfo> records = categoryRepository
                .findPageInScope(scope.categoryType(), scope.tenantId(), scope.shopId(),
                        parentId, status, keyword, query.offset(), (int) query.size())
                .stream()
                .map(this::toInfo)
                .toList();
        long total = categoryRepository.countInScope(scope.categoryType(), scope.tenantId(), scope.shopId(),
                parentId, status, keyword);
        return PageResult.of(records, total, query.page(), query.size());
    }

    public List<CategoryTreeInfo> tree(CategoryScope scope, Integer status) {
        validateStatus(status);
        List<Category> all = categoryRepository.findAllInScope(
                scope.categoryType(), scope.tenantId(), scope.shopId(), status);
        Map<Long, List<Category>> childrenByParent = all.stream()
                .collect(Collectors.groupingBy(
                        category -> category.getParentId() == null ? ROOT_PARENT_ID : category.getParentId(),
                        LinkedHashMap::new,
                        Collectors.toList()));
        return buildTree(ROOT_PARENT_ID, childrenByParent);
    }

    public CategoryInfo get(CategoryScope scope, Long categoryId) {
        return toInfo(requireCategory(scope, categoryId));
    }

    @Transactional(rollbackFor = Exception.class)
    public CategoryInfo create(CategoryScope scope, CreateCategoryRequest request) {
        int status = request.getStatus() == null ? CategoryStatus.ENABLED.getCode() : request.getStatus();
        validateStatus(status);
        Long parentId = normalizeParentId(request.getParentId());
        Category parent = loadParent(scope, parentId);
        if (categoryRepository.existsByCode(scope.categoryType(), scope.tenantId(), scope.shopId(),
                request.getCategoryCode(), null)) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_CODE_DUPLICATED,
                    Map.of("categoryCode", request.getCategoryCode()));
        }
        if (categoryRepository.existsByName(scope.categoryType(), scope.tenantId(), scope.shopId(),
                parentId, request.getCategoryName(), null)) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_NAME_DUPLICATED,
                    Map.of("categoryName", request.getCategoryName()));
        }

        Long id = IdWorker.getId();
        String parentPath = parent == null ? ROOT_PATH : parent.getPath();
        Category category = Category.builder()
                .id(id)
                .categoryType(scope.categoryType())
                .tenantId(scope.tenantId())
                .shopId(scope.shopId())
                .parentId(parentId)
                .categoryCode(request.getCategoryCode())
                .categoryName(request.getCategoryName())
                .level(parent == null ? 1 : parent.getLevel() + 1)
                .path(parentPath + id + "/")
                .icon(request.getIcon())
                .sortNo(request.getSortNo() == null ? 0 : request.getSortNo())
                .status(status)
                .description(request.getDescription())
                .build();
        try {
            categoryRepository.insert(category);
        } catch (DuplicateKeyException e) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_CODE_DUPLICATED,
                    Map.of("categoryCode", request.getCategoryCode()));
        }
        log.info("[CATEGORY] 新增分类 scope={} categoryId={} code={}",
                scope, category.getId(), category.getCategoryCode());
        return toInfo(category);
    }

    @Transactional(rollbackFor = Exception.class)
    public CategoryInfo update(CategoryScope scope, Long categoryId, UpdateCategoryRequest request) {
        Category category = requireCategory(scope, categoryId);
        Long currentParentId = normalizeParentId(category.getParentId());
        Long targetParentId = request.getParentId() == null
                ? currentParentId
                : normalizeParentId(request.getParentId());
        boolean parentChanged = !Objects.equals(currentParentId, targetParentId);

        int newLevel;
        String newPath;
        if (targetParentId == ROOT_PARENT_ID) {
            newLevel = 1;
            newPath = ROOT_PATH + categoryId + "/";
        } else {
            Category parent = loadParent(scope, targetParentId);
            if (parent.getId().equals(categoryId) || parent.getPath().startsWith(category.getPath())) {
                throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_CYCLE_DETECTED,
                        Map.of("categoryId", categoryId, "parentId", targetParentId));
            }
            newLevel = parent.getLevel() + 1;
            newPath = parent.getPath() + categoryId + "/";
        }

        if (categoryRepository.existsByName(scope.categoryType(), scope.tenantId(), scope.shopId(),
                targetParentId, request.getCategoryName(), categoryId)) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_NAME_DUPLICATED,
                    Map.of("categoryName", request.getCategoryName(), "parentId", targetParentId));
        }

        if (parentChanged) {
            int currentLevel = category.getLevel() == null ? 1 : category.getLevel();
            categoryRepository.moveSubtree(scope.categoryType(), scope.tenantId(), scope.shopId(),
                    category.getPath(), newPath, newLevel - currentLevel);
            categoryRepository.updateParentId(categoryId, targetParentId);
        }

        Integer sortNo = request.getSortNo() == null ? category.getSortNo() : request.getSortNo();
        categoryRepository.updateBasic(categoryId, request.getCategoryName(), request.getIcon(),
                sortNo, request.getDescription());
        log.info("[CATEGORY] 修改分类 scope={} categoryId={} parentChanged={}",
                scope, categoryId, parentChanged);
        syncVersionRepository.bumpByCategory(categoryId);
        return toInfo(requireCategory(scope, categoryId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(CategoryScope scope, Long categoryId) {
        requireCategory(scope, categoryId);
        if (categoryRepository.existsChildren(scope.categoryType(), scope.tenantId(), scope.shopId(), categoryId)) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_HAS_CHILDREN,
                    Map.of("categoryId", categoryId));
        }
        if (categoryRepository.countSpuReferences(categoryId) > 0) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_REFERENCED_BY_SPU,
                    Map.of("categoryId", categoryId));
        }
        categoryRepository.softDelete(categoryId);
        log.info("[CATEGORY] 删除分类 scope={} categoryId={}", scope, categoryId);
    }

    public void changeStatus(CategoryScope scope, Long categoryId, Integer status) {
        validateStatus(status);
        requireCategory(scope, categoryId);
        categoryRepository.updateStatus(categoryId, status);
        syncVersionRepository.bumpByCategory(categoryId);
        log.info("[CATEGORY] 分类状态变更 scope={} categoryId={} status={}", scope, categoryId, status);
    }

    @Transactional(rollbackFor = Exception.class)
    public void sort(CategoryScope scope, SortCategoryRequest request) {
        Set<Long> categoryIds = new HashSet<>();
        for (CategorySortItem item : request.getItems()) {
            if (!categoryIds.add(item.getId())) {
                throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_REQUEST_INVALID,
                        Map.of("duplicatedCategoryId", item.getId()));
            }
        }
        List<Category> found = categoryRepository.findByIdsInScope(
                categoryIds, scope.categoryType(), scope.tenantId(), scope.shopId());
        if (found.size() != categoryIds.size()) {
            Set<Long> missing = new HashSet<>(categoryIds);
            found.forEach(category -> missing.remove(category.getId()));
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_NOT_FOUND,
                    Map.of("categoryIds", missing));
        }
        for (CategorySortItem item : request.getItems()) {
            categoryRepository.updateSortNo(item.getId(), item.getSortNo());
        }
        log.info("[CATEGORY] 分类排序 scope={} size={}", scope, request.getItems().size());
    }

    private List<CategoryTreeInfo> buildTree(Long parentId, Map<Long, List<Category>> childrenByParent) {
        return childrenByParent.getOrDefault(parentId, List.of()).stream()
                .map(category -> CategoryTreeInfo.builder()
                        .id(category.getId())
                        .parentId(category.getParentId())
                        .categoryCode(category.getCategoryCode())
                        .categoryName(category.getCategoryName())
                        .level(category.getLevel())
                        .icon(category.getIcon())
                        .sortNo(category.getSortNo())
                        .status(category.getStatus())
                        .children(buildTree(category.getId(), childrenByParent))
                        .build())
                .toList();
    }

    private Category requireCategory(CategoryScope scope, Long categoryId) {
        return categoryRepository.findByIdInScope(categoryId,
                        scope.categoryType(), scope.tenantId(), scope.shopId())
                .orElseThrow(() -> new CategoryNotFoundException(categoryId));
    }

    /** 校验并返回父分类；parentId=0 时返回 null，表示根分类。 */
    private Category loadParent(CategoryScope scope, Long parentId) {
        if (parentId == null || parentId == ROOT_PARENT_ID) {
            return null;
        }
        if (parentId < 0) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_PARENT_INVALID,
                    Map.of("parentId", parentId));
        }
        return categoryRepository.findByIdInScope(parentId,
                        scope.categoryType(), scope.tenantId(), scope.shopId())
                .orElseThrow(() -> new CategoryBusinessException(CategoryErrorCode.CATEGORY_PARENT_NOT_FOUND,
                        Map.of("parentId", parentId)));
    }

    private Long normalizeParentId(Long parentId) {
        return parentId == null ? ROOT_PARENT_ID : parentId;
    }

    private void validateStatus(Integer status) {
        if (status != null && CategoryStatus.fromCode(status) == null) {
            throw new CategoryBusinessException(CategoryErrorCode.CATEGORY_REQUEST_INVALID,
                    Map.of("status", String.valueOf(status)));
        }
    }

    private CategoryInfo toInfo(Category category) {
        return CategoryInfo.builder()
                .id(category.getId())
                .categoryType(category.getCategoryType())
                .tenantId(category.getTenantId())
                .shopId(category.getShopId())
                .parentId(category.getParentId())
                .categoryCode(category.getCategoryCode())
                .categoryName(category.getCategoryName())
                .level(category.getLevel())
                .path(category.getPath())
                .icon(category.getIcon())
                .sortNo(category.getSortNo())
                .status(category.getStatus())
                .description(category.getDescription())
                .createdAt(category.getCreatedAt())
                .updatedAt(category.getUpdatedAt())
                .build();
    }
}
