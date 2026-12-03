package com.dinnerplan.shopping.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.mealplan.mapper.MealPlanMapper;
import com.dinnerplan.mealplan.model.MealPlan;
import com.dinnerplan.shopping.domain.FormulaLine;
import com.dinnerplan.shopping.domain.MergedIngredient;
import com.dinnerplan.shopping.domain.PlanIngredientRow;
import com.dinnerplan.shopping.domain.RecipeFormula;
import com.dinnerplan.shopping.dto.UpdateShoppingItemRequest;
import com.dinnerplan.shopping.mapper.ShoppingListItemMapper;
import com.dinnerplan.shopping.mapper.ShoppingListMapper;
import com.dinnerplan.shopping.mapper.ShoppingMapper;
import com.dinnerplan.shopping.model.ShoppingList;
import com.dinnerplan.shopping.model.ShoppingListItem;
import com.dinnerplan.shopping.vo.ShoppingItemUpdateVO;
import com.dinnerplan.shopping.vo.ShoppingItemVO;
import com.dinnerplan.shopping.vo.ShoppingListVO;
import com.dinnerplan.shopping.vo.ShoppingSummaryVO;
import com.dinnerplan.space.service.SpaceService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;



@Service
@RequiredArgsConstructor
public class ShoppingListService {

    private static final Set<String> ITEM_STATUSES = Set.of("PENDING", "PURCHASED", "SKIPPED");
    private static final Set<String> SKIP_REASONS = Set.of("PANTRY", "OWNED");

    private final ShoppingMapper shoppingMapper;
    private final ShoppingListMapper shoppingListMapper;
    private final ShoppingListItemMapper shoppingListItemMapper;
    private final MealPlanMapper mealPlanMapper;
    private final SpaceService spaceService;

    /**
     * 生成 / 重新生成清单。
     *
     * <p>并发生成靠计划行锁串行化，配合唯一键兜底。隔离级别用 READ COMMITTED：
     * upsert 之后还要读回清单与清单项，REPEATABLE READ 的旧快照会看不到
     * 其他事务刚提交的行，导致误判为空。</p>
     */
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public ShoppingListVO generate(Long userId, Long planId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        // 行锁：并发生成串行化，配合唯一键兜底
        MealPlan plan = mealPlanMapper.selectForUpdate(planId, spaceId);
        if (plan == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if (!"CONFIRMED".equals(plan.getStatus())) {
            throw stateException(plan.getStatus());
        }

        List<PlanIngredientRow> rows = shoppingMapper.selectIngredientRows(planId);
        List<MergedIngredient> merged = QuantityAggregator.aggregate(plan.getServings(), toFormulas(rows));

        shoppingMapper.upsertList(spaceId, planId, plan.getVersion());
        // 锁定读：并发下普通快照读可能看不到其他事务刚提交的清单，导致误判“清单生成失败”
        ShoppingList list = shoppingListMapper.selectOne(new LambdaQueryWrapper<ShoppingList>()
                .eq(ShoppingList::getPlanId, planId)
                .last("FOR UPDATE"));
        if (list == null) {
            throw new BizException(ErrorCode.INTERNAL, "清单生成失败");
        }

        if (!merged.isEmpty()) {
            List<ShoppingListItem> items = new ArrayList<>();
            for (MergedIngredient ingredient : merged) {
                ShoppingListItem item = new ShoppingListItem();
                item.setListId(list.getId());
                item.setIngredientId(ingredient.ingredientId());
                item.setRequiredQty(ingredient.requiredQty());
                item.setUnit(ingredient.unit());
                item.setPantry(ingredient.pantry());
                if (ingredient.pantry()) {
                    item.setStatus("SKIPPED");
                    item.setSkipReason("PANTRY");
                } else {
                    item.setStatus("PENDING");
                }
                items.add(item);
            }
            shoppingMapper.upsertItems(list.getId(), items);
        }
        shoppingMapper.deleteMissingIngredients(list.getId(), merged.stream()
                .map(MergedIngredient::ingredientId).toList());
        refreshListState(list.getId());
        return buildVO(shoppingListMapper.selectById(list.getId()), plan);
    }

    public ShoppingListVO get(Long userId, Long listId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        ShoppingList list = shoppingListMapper.selectOne(new LambdaQueryWrapper<ShoppingList>()
                .eq(ShoppingList::getId, listId)
                .eq(ShoppingList::getSpaceId, spaceId));
        if (list == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        MealPlan plan = mealPlanMapper.selectById(list.getPlanId());
        if (plan == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return buildVO(list, plan);
    }

    @Transactional(rollbackFor = Exception.class)
    public ShoppingItemUpdateVO updateItem(Long userId, Long listId, Long itemId,
                                           UpdateShoppingItemRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        ShoppingList list = shoppingListMapper.selectOne(new LambdaQueryWrapper<ShoppingList>()
                .eq(ShoppingList::getId, listId)
                .eq(ShoppingList::getSpaceId, spaceId));
        if (list == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        MealPlan plan = mealPlanMapper.selectById(list.getPlanId());
        if (plan == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if (!"CONFIRMED".equals(plan.getStatus())) {
            throw stateException(plan.getStatus());
        }
        ShoppingListItem item = shoppingListItemMapper.selectOne(
                new LambdaQueryWrapper<ShoppingListItem>()
                        .eq(ShoppingListItem::getId, itemId)
                        .eq(ShoppingListItem::getListId, listId));
        if (item == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if (request.getStatus() == null && request.getNote() == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "至少传 status 或 note 之一");
        }
        if (request.getStatus() == null && request.getSkipReason() != null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "skipReason 必须与 status 一起提交");
        }

        String newStatus = request.getStatus() == null ? item.getStatus() : request.getStatus();
        if (!ITEM_STATUSES.contains(newStatus)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "status 不合法");
        }
        String newSkipReason = item.getSkipReason();
        LocalDateTime newPurchasedAt = item.getPurchasedAt();

        if (request.getStatus() != null) {
            if ("SKIPPED".equals(newStatus)) {
                if (request.getSkipReason() == null || !SKIP_REASONS.contains(request.getSkipReason())) {
                    throw new BizException(ErrorCode.INVALID_PARAM,
                            "status=SKIPPED 时 skipReason 必须为 PANTRY 或 OWNED");
                }
                newSkipReason = request.getSkipReason();
                newPurchasedAt = null;
            } else {
                if (request.getSkipReason() != null) {
                    throw new BizException(ErrorCode.INVALID_PARAM, "skipReason 仅在 SKIPPED 时允许");
                }
                newSkipReason = null;
                if ("PURCHASED".equals(newStatus)) {
                    if (newPurchasedAt == null) {
                        newPurchasedAt = LocalDateTime.now();
                    }
                } else {
                    newPurchasedAt = null;
                }
            }
        }

        String newNote = request.getNote() == null ? item.getNote() : blankToNull(request.getNote());
        shoppingListItemMapper.update(null, new LambdaUpdateWrapper<ShoppingListItem>()
                .eq(ShoppingListItem::getId, itemId)
                .eq(ShoppingListItem::getListId, listId)
                .set(ShoppingListItem::getStatus, newStatus)
                .set(ShoppingListItem::getSkipReason, newSkipReason)
                .set(ShoppingListItem::getPurchasedAt, newPurchasedAt)
                .set(ShoppingListItem::getNote, newNote));

        refreshListState(listId);
        List<ShoppingItemVO> items = shoppingMapper.selectItemVOs(listId);
        ShoppingItemVO itemVO = items.stream()
                .filter(vo -> itemId.equals(vo.getId()))
                .findFirst()
                .orElse(null);
        return new ShoppingItemUpdateVO(itemVO, summarize(items));
    }

    private List<RecipeFormula> toFormulas(List<PlanIngredientRow> rows) {
        Map<Long, Integer> baseServings = new LinkedHashMap<>();
        Map<Long, List<FormulaLine>> linesByRecipe = new LinkedHashMap<>();
        for (PlanIngredientRow row : rows) {
            baseServings.putIfAbsent(row.getRecipeId(), row.getBaseServings());
            linesByRecipe.computeIfAbsent(row.getRecipeId(), key -> new ArrayList<>())
                    .add(new FormulaLine(row.getIngredientId(), row.getName(), row.getCategory(),
                            row.getUnit(), Boolean.TRUE.equals(row.getPantry()), row.getQuantity()));
        }
        List<RecipeFormula> formulas = new ArrayList<>();
        baseServings.forEach((recipeId, base) ->
                formulas.add(new RecipeFormula(base, linesByRecipe.get(recipeId))));
        return formulas;
    }

    /**
     * 重算清单状态：待购为 0 → DONE，否则 ACTIVE。
     */
    private void refreshListState(Long listId) {
        Long pending = shoppingListItemMapper.selectCount(new LambdaQueryWrapper<ShoppingListItem>()
                .eq(ShoppingListItem::getListId, listId)
                .eq(ShoppingListItem::getStatus, "PENDING"));
        ShoppingList list = shoppingListMapper.selectById(listId);
        if (list == null) {
            return;
        }
        boolean done = pending == null || pending == 0;
        LocalDateTime completedAt = done
                ? (list.getCompletedAt() == null ? LocalDateTime.now() : list.getCompletedAt())
                : null;
        shoppingListMapper.update(null, new LambdaUpdateWrapper<ShoppingList>()
                .eq(ShoppingList::getId, listId)
                .set(ShoppingList::getStatus, done ? "DONE" : "ACTIVE")
                .set(ShoppingList::getCompletedAt, completedAt));
    }

    private ShoppingListVO buildVO(ShoppingList list, MealPlan plan) {
        List<ShoppingItemVO> items = shoppingMapper.selectItemVOs(list.getId());
        ShoppingListVO vo = new ShoppingListVO();
        vo.setId(list.getId());
        vo.setPlanId(list.getPlanId());
        vo.setPlanDate(plan.getPlanDate());
        vo.setStatus(list.getStatus());
        vo.setStale("CONFIRMED".equals(plan.getStatus())
                && !Objects.equals(list.getPlanVersion(), plan.getVersion()));
        vo.setEditable("CONFIRMED".equals(plan.getStatus()));
        vo.setPlanVersion(list.getPlanVersion());
        vo.setGeneratedAt(list.getGeneratedAt());
        vo.setCompletedAt(list.getCompletedAt());
        vo.setSummary(summarize(items));
        vo.setItems(items);
        return vo;
    }

    private ShoppingSummaryVO summarize(List<ShoppingItemVO> items) {
        int pending = 0;
        int purchased = 0;
        int skipped = 0;
        int pantry = 0;
        int owned = 0;
        for (ShoppingItemVO item : items) {
            if ("PENDING".equals(item.getStatus())) {
                pending++;
            } else if ("PURCHASED".equals(item.getStatus())) {
                purchased++;
            } else if ("SKIPPED".equals(item.getStatus())) {
                skipped++;
                if ("PANTRY".equals(item.getSkipReason())) {
                    pantry++;
                } else if ("OWNED".equals(item.getSkipReason())) {
                    owned++;
                }
            }
        }
        ShoppingSummaryVO summary = new ShoppingSummaryVO();
        summary.setTotalCount(items.size());
        summary.setPendingCount(pending);
        summary.setPurchasedCount(purchased);
        summary.setSkippedCount(skipped);
        summary.setPantrySkippedCount(pantry);
        summary.setOwnedSkippedCount(owned);
        return summary;
    }

    private BizException stateException(String status) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", status);
        return new BizException(ErrorCode.INVALID_STATE, "当前状态不允许该操作", data);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
