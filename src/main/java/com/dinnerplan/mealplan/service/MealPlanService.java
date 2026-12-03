package com.dinnerplan.mealplan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dinnerplan.common.api.PageResult;
import com.dinnerplan.common.constant.Limits;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.common.util.PageUtils;
import com.dinnerplan.mealplan.dto.CreateMealPlanRequest;
import com.dinnerplan.mealplan.dto.PlanItemRequest;
import com.dinnerplan.mealplan.dto.UpdateMealPlanRequest;
import com.dinnerplan.mealplan.mapper.MealPlanItemMapper;
import com.dinnerplan.mealplan.mapper.MealPlanMapper;
import com.dinnerplan.mealplan.model.MealPlan;
import com.dinnerplan.mealplan.model.MealPlanItem;
import com.dinnerplan.mealplan.vo.MealPlanDetailVO;
import com.dinnerplan.mealplan.vo.MealPlanItemVO;
import com.dinnerplan.mealplan.vo.MealPlanShoppingRefVO;
import com.dinnerplan.mealplan.vo.MealPlanSummaryVO;
import com.dinnerplan.recipe.mapper.RecipeCategoryMapper;
import com.dinnerplan.recipe.mapper.RecipeMapper;
import com.dinnerplan.recipe.model.Recipe;
import com.dinnerplan.recipe.model.RecipeCategory;
import com.dinnerplan.shopping.mapper.ShoppingListItemMapper;
import com.dinnerplan.shopping.mapper.ShoppingListMapper;
import com.dinnerplan.shopping.model.ShoppingList;
import com.dinnerplan.shopping.model.ShoppingListItem;
import com.dinnerplan.shopping.service.ShoppingListService;
import com.dinnerplan.space.service.SpaceService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;



@Service
@RequiredArgsConstructor
public class MealPlanService {

    private static final Set<String> STATUSES = Set.of("DRAFT", "CONFIRMED", "COMPLETED");

    private final MealPlanMapper mealPlanMapper;
    private final MealPlanItemMapper mealPlanItemMapper;
    private final RecipeMapper recipeMapper;
    private final RecipeCategoryMapper recipeCategoryMapper;
    private final ShoppingListMapper shoppingListMapper;
    private final ShoppingListItemMapper shoppingListItemMapper;
    private final ShoppingListService shoppingListService;
    private final SpaceService spaceService;

    @Transactional(rollbackFor = Exception.class)
    public MealPlanDetailVO create(Long userId, CreateMealPlanRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        List<Long> recipeIds = validateRecipeItems(request.getItems(), spaceId);
        MealPlan existing = findByDate(spaceId, request.getPlanDate());
        if (existing != null) {
            throw planDateExists(existing.getId());
        }

        MealPlan plan = new MealPlan();
        plan.setSpaceId(spaceId);
        plan.setPlanDate(request.getPlanDate());
        plan.setServings(request.getServings() == null
                ? Limits.DEFAULT_SERVINGS : request.getServings());
        plan.setStatus("DRAFT");
        plan.setRemark(blankToNull(request.getRemark()));
        plan.setVersion(0);
        try {
            mealPlanMapper.insert(plan);
        } catch (DuplicateKeyException ex) {
            MealPlan concurrent = findByDate(spaceId, request.getPlanDate());
            throw planDateExists(concurrent == null ? null : concurrent.getId());
        }
        insertItems(plan.getId(), recipeIds);
        return detailInternal(requirePlan(plan.getId(), spaceId), spaceId);
    }

    public PageResult<MealPlanSummaryVO> list(Long userId, String status, LocalDate from,
                                              LocalDate to, Integer page, Integer size) {
        Long spaceId = spaceService.requireSpaceId(userId);
        String statusFilter = blankToNull(status);
        if (statusFilter != null && !STATUSES.contains(statusFilter)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "status 不合法");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "from 不能晚于 to");
        }
        int pageNo = PageUtils.normalizePage(page);
        int pageSize = PageUtils.normalizeSize(size);

        LambdaQueryWrapper<MealPlan> query = new LambdaQueryWrapper<MealPlan>()
                .eq(MealPlan::getSpaceId, spaceId)
                .eq(statusFilter != null, MealPlan::getStatus, statusFilter)
                .ge(from != null, MealPlan::getPlanDate, from)
                .le(to != null, MealPlan::getPlanDate, to)
                .orderByDesc(MealPlan::getPlanDate)
                .orderByDesc(MealPlan::getId);
        Page<MealPlan> pageResult = mealPlanMapper.selectPage(new Page<>(pageNo, pageSize), query);
        return PageResult.of(buildSummaries(pageResult.getRecords()),
                pageResult.getTotal(), pageNo, pageSize);
    }

    public MealPlanDetailVO detail(Long userId, Long planId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        return detailInternal(requirePlan(planId, spaceId), spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public MealPlanDetailVO update(Long userId, Long planId, UpdateMealPlanRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        MealPlan plan = requirePlan(planId, spaceId);
        if (!"DRAFT".equals(plan.getStatus())) {
            throw stateException(plan.getStatus());
        }
        List<Long> recipeIds = validateRecipeItems(request.getItems(), spaceId);
        Integer servings = request.getServings() == null ? plan.getServings() : request.getServings();

        int rows = mealPlanMapper.update(null, new LambdaUpdateWrapper<MealPlan>()
                .eq(MealPlan::getId, planId)
                .eq(MealPlan::getSpaceId, spaceId)
                .eq(MealPlan::getStatus, "DRAFT")
                .eq(MealPlan::getVersion, request.getVersion())
                .set(MealPlan::getServings, servings)
                .set(MealPlan::getRemark, blankToNull(request.getRemark()))
                .setSql("version = version + 1"));
        if (rows == 0) {
            checkFailedUpdate(planId, spaceId, request.getVersion(), "DRAFT");
        }
        mealPlanItemMapper.delete(new LambdaQueryWrapper<MealPlanItem>()
                .eq(MealPlanItem::getPlanId, planId));
        insertItems(planId, recipeIds);
        return detailInternal(requirePlan(planId, spaceId), spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public MealPlanDetailVO confirm(Long userId, Long planId, Integer version,
                                    Boolean generateShoppingList) {
        Long spaceId = spaceService.requireSpaceId(userId);
        int rows = mealPlanMapper.update(null, new LambdaUpdateWrapper<MealPlan>()
                .eq(MealPlan::getId, planId)
                .eq(MealPlan::getSpaceId, spaceId)
                .eq(MealPlan::getStatus, "DRAFT")
                .eq(MealPlan::getVersion, version)
                .set(MealPlan::getStatus, "CONFIRMED")
                .set(MealPlan::getConfirmedAt, LocalDateTime.now())
                .setSql("version = version + 1"));
        if (rows == 0) {
            checkFailedUpdate(planId, spaceId, version, "DRAFT");
        }

        // 撤回修改后重新确认时，旧清单已过期：默认情况下先删除旧清单，再按最新菜单重建。
        // 首次确认是否生成、以及本次是否重建，由 generateShoppingList 控制。
        ShoppingList existingList = shoppingListMapper.selectOne(
                new LambdaQueryWrapper<ShoppingList>()
                        .eq(ShoppingList::getPlanId, planId));
        boolean shouldGenerate = generateShoppingList == null
                ? existingList != null
                : generateShoppingList;
        if (shouldGenerate) {
            if (existingList != null) {
                shoppingListMapper.deleteById(existingList.getId());
            }
            shoppingListService.generate(userId, planId);
        }

        return detailInternal(requirePlan(planId, spaceId), spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public MealPlanDetailVO reopen(Long userId, Long planId, Integer version) {
        Long spaceId = spaceService.requireSpaceId(userId);
        int rows = mealPlanMapper.update(null, new LambdaUpdateWrapper<MealPlan>()
                .eq(MealPlan::getId, planId)
                .eq(MealPlan::getSpaceId, spaceId)
                .eq(MealPlan::getStatus, "CONFIRMED")
                .eq(MealPlan::getVersion, version)
                .set(MealPlan::getStatus, "DRAFT")
                .set(MealPlan::getConfirmedAt, null)
                .setSql("version = version + 1"));
        if (rows == 0) {
            checkFailedUpdate(planId, spaceId, version, "CONFIRMED");
        }
        // 撤回后菜单会继续修改，旧采购清单已失效，直接删除（清单项级联删除）。
        shoppingListMapper.delete(new LambdaQueryWrapper<ShoppingList>()
                .eq(ShoppingList::getPlanId, planId));
        return detailInternal(requirePlan(planId, spaceId), spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public MealPlanDetailVO complete(Long userId, Long planId, Integer version) {
        Long spaceId = spaceService.requireSpaceId(userId);
        LocalDateTime now = LocalDateTime.now();
        int rows = mealPlanMapper.update(null, new LambdaUpdateWrapper<MealPlan>()
                .eq(MealPlan::getId, planId)
                .eq(MealPlan::getSpaceId, spaceId)
                .eq(MealPlan::getStatus, "CONFIRMED")
                .eq(MealPlan::getVersion, version)
                .set(MealPlan::getStatus, "COMPLETED")
                .set(MealPlan::getCompletedAt, now)
                .setSql("version = version + 1"));
        if (rows == 0) {
            checkFailedUpdate(planId, spaceId, version, "CONFIRMED");
        }
        ShoppingList list = shoppingListMapper.selectOne(new LambdaQueryWrapper<ShoppingList>()
                .eq(ShoppingList::getPlanId, planId));
        if (list != null) {
            list.setStatus("DONE");
            list.setCompletedAt(now);
            shoppingListMapper.updateById(list);
        }
        return detailInternal(requirePlan(planId, spaceId), spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long planId, Integer version) {
        Long spaceId = spaceService.requireSpaceId(userId);
        if (version == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "version 不能为空");
        }
        int rows = mealPlanMapper.delete(new LambdaQueryWrapper<MealPlan>()
                .eq(MealPlan::getId, planId)
                .eq(MealPlan::getSpaceId, spaceId)
                .in(MealPlan::getStatus, "DRAFT", "CONFIRMED")
                .eq(MealPlan::getVersion, version));
        if (rows == 0) {
            MealPlan current = mealPlanMapper.selectOne(new LambdaQueryWrapper<MealPlan>()
                    .eq(MealPlan::getId, planId)
                    .eq(MealPlan::getSpaceId, spaceId));
            if (current == null) {
                throw new BizException(ErrorCode.NOT_FOUND);
            }
            if (!Objects.equals(current.getVersion(), version)) {
                throw versionConflict(current.getVersion());
            }
            throw stateException(current.getStatus());
        }
        // shopping_list 通过 fk_shopping_list_plan ON DELETE CASCADE 一并清理。
    }

    private List<MealPlanSummaryVO> buildSummaries(List<MealPlan> plans) {
        if (plans.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> planIds = plans.stream().map(MealPlan::getId).toList();
        List<MealPlanItem> allItems = mealPlanItemMapper.selectList(
                new LambdaQueryWrapper<MealPlanItem>()
                        .in(MealPlanItem::getPlanId, planIds)
                        .orderByAsc(MealPlanItem::getSort)
                        .orderByAsc(MealPlanItem::getId));
        Map<Long, List<MealPlanItem>> itemsByPlan = allItems.stream()
                .collect(Collectors.groupingBy(MealPlanItem::getPlanId,
                        LinkedHashMap::new, Collectors.toList()));
        Map<Long, Recipe> recipes = loadRecipes(allItems.stream()
                .map(MealPlanItem::getRecipeId).toList());

        List<MealPlanSummaryVO> summaries = new ArrayList<>();
        for (MealPlan plan : plans) {
            List<MealPlanItem> items = itemsByPlan.getOrDefault(plan.getId(), List.of());
            MealPlanSummaryVO vo = new MealPlanSummaryVO();
            vo.setId(plan.getId());
            vo.setPlanDate(plan.getPlanDate());
            vo.setServings(plan.getServings());
            vo.setStatus(plan.getStatus());
            vo.setRecipeNames(items.stream()
                    .map(item -> recipes.get(item.getRecipeId()))
                    .filter(Objects::nonNull)
                    .map(Recipe::getName)
                    .limit(3)
                    .toList());
            vo.setRecipeCount(items.size());
            vo.setTotalCookMinutes(items.stream()
                    .map(item -> recipes.get(item.getRecipeId()))
                    .filter(Objects::nonNull)
                    .map(Recipe::getCookMinutes)
                    .filter(Objects::nonNull)
                    .mapToInt(Integer::intValue)
                    .sum());
            vo.setCreatedAt(plan.getCreatedAt());
            summaries.add(vo);
        }
        return summaries;
    }

    private MealPlanDetailVO detailInternal(MealPlan plan, Long spaceId) {
        List<MealPlanItem> items = mealPlanItemMapper.selectList(
                new LambdaQueryWrapper<MealPlanItem>()
                        .eq(MealPlanItem::getPlanId, plan.getId())
                        .orderByAsc(MealPlanItem::getSort)
                        .orderByAsc(MealPlanItem::getId));
        Map<Long, Recipe> recipes = loadRecipes(items.stream()
                .map(MealPlanItem::getRecipeId).toList());
        Map<Long, String> categoryNames = loadCategoryNames(recipes.values());

        List<MealPlanItemVO> itemVOs = new ArrayList<>();
        int totalCookMinutes = 0;
        for (MealPlanItem item : items) {
            Recipe recipe = recipes.get(item.getRecipeId());
            MealPlanItemVO vo = new MealPlanItemVO();
            vo.setId(item.getId());
            vo.setRecipeId(item.getRecipeId());
            vo.setSort(item.getSort());
            if (recipe != null) {
                vo.setName(recipe.getName());
                vo.setImageUrl(recipe.getImageUrl());
                vo.setCategory(categoryNames.getOrDefault(recipe.getCategoryId(), "其他"));
                vo.setCookMinutes(recipe.getCookMinutes());
                vo.setBaseServings(recipe.getBaseServings());
                totalCookMinutes += recipe.getCookMinutes() == null ? 0 : recipe.getCookMinutes();
            }
            itemVOs.add(vo);
        }

        MealPlanDetailVO vo = new MealPlanDetailVO();
        vo.setId(plan.getId());
        vo.setPlanDate(plan.getPlanDate());
        vo.setServings(plan.getServings());
        vo.setStatus(plan.getStatus());
        vo.setRemark(plan.getRemark());
        vo.setVersion(plan.getVersion());
        vo.setTotalCookMinutes(totalCookMinutes);
        vo.setItems(itemVOs);
        vo.setConfirmedAt(plan.getConfirmedAt());
        vo.setCompletedAt(plan.getCompletedAt());
        vo.setCreatedAt(plan.getCreatedAt());
        vo.setUpdatedAt(plan.getUpdatedAt());
        vo.setShoppingList(buildShoppingRef(plan));
        return vo;
    }

    private MealPlanShoppingRefVO buildShoppingRef(MealPlan plan) {
        ShoppingList list = shoppingListMapper.selectOne(new LambdaQueryWrapper<ShoppingList>()
                .eq(ShoppingList::getPlanId, plan.getId()));
        if (list == null) {
            return null;
        }
        Long total = shoppingListItemMapper.selectCount(new LambdaQueryWrapper<ShoppingListItem>()
                .eq(ShoppingListItem::getListId, list.getId()));
        Long pending = shoppingListItemMapper.selectCount(new LambdaQueryWrapper<ShoppingListItem>()
                .eq(ShoppingListItem::getListId, list.getId())
                .eq(ShoppingListItem::getStatus, "PENDING"));
        MealPlanShoppingRefVO ref = new MealPlanShoppingRefVO();
        ref.setId(list.getId());
        ref.setStatus(list.getStatus());
        ref.setStale("CONFIRMED".equals(plan.getStatus())
                && !Objects.equals(list.getPlanVersion(), plan.getVersion()));
        ref.setPendingCount(pending.intValue());
        ref.setTotalCount(total.intValue());
        return ref;
    }

    private Map<Long, Recipe> loadRecipes(Collection<Long> recipeIds) {
        Set<Long> distinct = recipeIds.stream().filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (distinct.isEmpty()) {
            return new HashMap<>();
        }
        return recipeMapper.selectBatchIds(distinct).stream()
                .collect(Collectors.toMap(Recipe::getId, Function.identity()));
    }

    private Map<Long, String> loadCategoryNames(Collection<Recipe> recipes) {
        Set<Long> categoryIds = recipes.stream()
                .map(Recipe::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (categoryIds.isEmpty()) {
            return new HashMap<>();
        }
        return recipeCategoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(RecipeCategory::getId, RecipeCategory::getName));
    }

    private List<Long> validateRecipeItems(List<PlanItemRequest> items, Long spaceId) {
        if (items == null || items.isEmpty() || items.size() > Limits.MAX_PLAN_ITEMS) {
            throw new BizException(ErrorCode.INVALID_PARAM,
                    "菜品数量必须在 " + Limits.MIN_PLAN_ITEMS + "-" + Limits.MAX_PLAN_ITEMS + " 之间");
        }
        LinkedHashSet<Long> recipeIds = new LinkedHashSet<>();
        for (PlanItemRequest item : items) {
            if (item == null || item.getRecipeId() == null) {
                throw new BizException(ErrorCode.INVALID_PARAM, "recipeId 不能为空");
            }
            if (!recipeIds.add(item.getRecipeId())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "菜品不能重复");
            }
        }
        Long visibleCount = recipeMapper.selectCount(new LambdaQueryWrapper<Recipe>()
                .in(Recipe::getId, recipeIds)
                .eq(Recipe::getSpaceId, spaceId));
        if (visibleCount == null || visibleCount != recipeIds.size()) {
            throw new BizException(ErrorCode.NOT_FOUND, "菜谱不存在或无权访问");
        }
        return new ArrayList<>(recipeIds);
    }

    private void insertItems(Long planId, List<Long> recipeIds) {
        for (int i = 0; i < recipeIds.size(); i++) {
            MealPlanItem item = new MealPlanItem();
            item.setPlanId(planId);
            item.setRecipeId(recipeIds.get(i));
            item.setSort(i);
            mealPlanItemMapper.insert(item);
        }
    }

    private MealPlan requirePlan(Long planId, Long spaceId) {
        MealPlan plan = mealPlanMapper.selectOne(new LambdaQueryWrapper<MealPlan>()
                .eq(MealPlan::getId, planId)
                .eq(MealPlan::getSpaceId, spaceId));
        if (plan == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return plan;
    }

    private MealPlan findByDate(Long spaceId, LocalDate planDate) {
        if (planDate == null) {
            return null;
        }
        return mealPlanMapper.selectOne(new LambdaQueryWrapper<MealPlan>()
                .eq(MealPlan::getSpaceId, spaceId)
                .eq(MealPlan::getPlanDate, planDate));
    }

    private void checkFailedUpdate(Long planId, Long spaceId, Integer expectedVersion,
                                   String expectedStatus) {
        MealPlan current = mealPlanMapper.selectOne(new LambdaQueryWrapper<MealPlan>()
                .eq(MealPlan::getId, planId)
                .eq(MealPlan::getSpaceId, spaceId));
        if (current == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if (!Objects.equals(current.getStatus(), expectedStatus)) {
            throw stateException(current.getStatus());
        }
        if (!Objects.equals(current.getVersion(), expectedVersion)) {
            throw versionConflict(current.getVersion());
        }
        throw stateException(current.getStatus());
    }

    private BizException stateException(String status) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", status);
        return new BizException(ErrorCode.INVALID_STATE, "当前状态不允许该操作", data);
    }

    private BizException versionConflict(Integer version) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", version);
        return new BizException(ErrorCode.VERSION_CONFLICT, "数据已被修改，请刷新后重试", data);
    }

    private BizException planDateExists(Long planId) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (planId != null) {
            data.put("planId", planId);
        }
        return new BizException(ErrorCode.PLAN_DATE_EXISTS, "该日期已有计划", data);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
