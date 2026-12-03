package com.dinnerplan.fridge.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.fridge.dto.FridgeItemCreateRequest;
import com.dinnerplan.fridge.dto.FridgeItemUpdateRequest;
import com.dinnerplan.fridge.mapper.FridgeItemMapper;
import com.dinnerplan.fridge.model.FridgeItem;
import com.dinnerplan.fridge.vo.FridgeItemVO;
import com.dinnerplan.fridge.vo.FridgeOverviewVO;
import com.dinnerplan.fridge.vo.FridgeSuggestionVO;
import com.dinnerplan.ingredient.dto.IngredientSaveRequest;
import com.dinnerplan.ingredient.mapper.IngredientMapper;
import com.dinnerplan.ingredient.model.Ingredient;
import com.dinnerplan.ingredient.service.IngredientService;
import com.dinnerplan.recipe.mapper.RecipeIngredientMapper;
import com.dinnerplan.recipe.mapper.RecipeCategoryMapper;
import com.dinnerplan.recipe.mapper.RecipeMapper;
import com.dinnerplan.recipe.model.Recipe;
import com.dinnerplan.recipe.model.RecipeCategory;
import com.dinnerplan.recipe.model.RecipeIngredient;
import com.dinnerplan.space.service.SpaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FridgeService {

    private static final int EXPIRING_DAYS = 3;
    private static final int SUGGESTION_LIMIT = 4;
    private static final String ZONE_REFRIGERATED = "REFRIGERATED";
    private static final Set<String> ZONES = Set.of(ZONE_REFRIGERATED, "FROZEN");

    private final FridgeItemMapper fridgeItemMapper;
    private final IngredientMapper ingredientMapper;
    private final IngredientService ingredientService;
    private final RecipeMapper recipeMapper;
    private final RecipeIngredientMapper recipeIngredientMapper;
    private final RecipeCategoryMapper recipeCategoryMapper;
    private final SpaceService spaceService;

    public FridgeOverviewVO overview(Long userId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        List<FridgeItem> items = fridgeItemMapper.selectList(new LambdaQueryWrapper<FridgeItem>()
                .eq(FridgeItem::getSpaceId, spaceId));
        items.sort(Comparator
                .comparing(FridgeItem::getExpiryDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(FridgeItem::getId));

        Map<Long, Ingredient> ingredientMap = ingredientMap(
                items.stream().map(FridgeItem::getIngredientId).collect(Collectors.toSet()));
        LocalDate today = LocalDate.now();
        List<FridgeItemVO> itemVOs = items.stream()
                .map(item -> toVO(item, ingredientMap.get(item.getIngredientId()), today))
                .toList();

        FridgeOverviewVO overview = new FridgeOverviewVO();
        overview.setItems(itemVOs);
        overview.setTotal(itemVOs.size());
        overview.setExpiringCount((int) itemVOs.stream()
                .filter(item -> "EXPIRING".equals(item.getStatus())).count());
        overview.setExpiredCount((int) itemVOs.stream()
                .filter(item -> "EXPIRED".equals(item.getStatus())).count());
        overview.setSuggestions(suggest(spaceId, items));
        return overview;
    }

    @Transactional(rollbackFor = Exception.class)
    public FridgeItemVO create(Long userId, FridgeItemCreateRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        Ingredient ingredient = resolveIngredient(userId, spaceId, request);
        Long count = fridgeItemMapper.selectCount(new LambdaQueryWrapper<FridgeItem>()
                .eq(FridgeItem::getSpaceId, spaceId)
                .eq(FridgeItem::getIngredientId, ingredient.getId()));
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.INVALID_PARAM, "该食材已经在冰箱里，可以直接编辑数量");
        }
        LocalDate expiryDate = request.getExpiryDate();
        if (expiryDate != null && expiryDate.isBefore(LocalDate.now())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "保质期不能早于今天");
        }

        FridgeItem item = new FridgeItem();
        item.setSpaceId(spaceId);
        item.setIngredientId(ingredient.getId());
        item.setZone(normalizeZone(request.getZone()));
        item.setQuantity(normalizeQuantity(request.getQuantity()));
        item.setExpiryDate(expiryDate);
        fridgeItemMapper.insert(item);
        return toVO(item, ingredient, LocalDate.now());
    }

    private Ingredient resolveIngredient(Long userId, Long spaceId, FridgeItemCreateRequest request) {
        if (request.getIngredientId() != null) {
            return requireIngredient(spaceId, request.getIngredientId());
        }
        String name = request.getIngredientName() == null
                ? "" : request.getIngredientName().trim();
        if (name.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请输入食材名称");
        }
        Ingredient existing = ingredientMapper.selectOne(new LambdaQueryWrapper<Ingredient>()
                .eq(Ingredient::getSpaceId, spaceId)
                .eq(Ingredient::getName, name));
        if (existing != null) {
            if (!"ENABLED".equals(existing.getStatus())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "食材已停用");
            }
            return existing;
        }

        IngredientSaveRequest saveRequest = new IngredientSaveRequest();
        saveRequest.setName(name);
        saveRequest.setCategory(request.getCategory());
        saveRequest.setUnit(request.getUnit());
        saveRequest.setPantry(Boolean.TRUE.equals(request.getPantry()));
        Long ingredientId = ingredientService.create(userId, saveRequest).getId();
        return requireIngredient(spaceId, ingredientId);
    }

    @Transactional(rollbackFor = Exception.class)
    public FridgeItemVO update(Long userId, Long id, FridgeItemUpdateRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        FridgeItem existing = requireItem(spaceId, id);
        Ingredient ingredient = requireIngredient(spaceId, existing.getIngredientId());
        String zone = normalizeZone(request.getZone() == null ? existing.getZone() : request.getZone());

        if (request.getCategory() != null && !request.getCategory().isBlank()) {
            IngredientSaveRequest saveRequest = new IngredientSaveRequest();
            saveRequest.setName(ingredient.getName());
            saveRequest.setCategory(request.getCategory());
            saveRequest.setUnit(ingredient.getUnit());
            saveRequest.setPantry(Boolean.TRUE.equals(ingredient.getPantry()));
            ingredientService.update(userId, ingredient.getId(), saveRequest);
            ingredient = requireIngredient(spaceId, ingredient.getId());
        }

        fridgeItemMapper.update(null, new LambdaUpdateWrapper<FridgeItem>()
                .eq(FridgeItem::getId, id)
                .eq(FridgeItem::getSpaceId, spaceId)
                .set(FridgeItem::getZone, zone)
                .set(FridgeItem::getQuantity, normalizeQuantity(request.getQuantity()))
                .set(FridgeItem::getExpiryDate, request.getExpiryDate()));
        existing.setZone(zone);
        existing.setQuantity(normalizeQuantity(request.getQuantity()));
        existing.setExpiryDate(request.getExpiryDate());
        return toVO(existing, ingredient, LocalDate.now());
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long id) {
        Long spaceId = spaceService.requireSpaceId(userId);
        requireItem(spaceId, id);
        fridgeItemMapper.deleteById(id);
    }

    private List<FridgeSuggestionVO> suggest(Long spaceId, List<FridgeItem> items) {
        if (items.isEmpty()) {
            return List.of();
        }
        List<Recipe> recipes = recipeMapper.selectList(new LambdaQueryWrapper<Recipe>()
                .eq(Recipe::getSpaceId, spaceId)
                .eq(Recipe::getStatus, "ENABLED"));
        if (recipes.isEmpty()) {
            return List.of();
        }
        List<Long> recipeIds = recipes.stream().map(Recipe::getId).toList();
        List<RecipeIngredient> recipeIngredients = recipeIngredientMapper.selectList(
                new LambdaQueryWrapper<RecipeIngredient>()
                        .in(RecipeIngredient::getRecipeId, recipeIds));
        Map<Long, List<RecipeIngredient>> byRecipe = recipeIngredients.stream()
                .collect(Collectors.groupingBy(RecipeIngredient::getRecipeId));

        Set<Long> allIngredientIds = recipeIngredients.stream()
                .map(RecipeIngredient::getIngredientId)
                .collect(Collectors.toSet());
        Map<Long, Ingredient> allIngredients = ingredientMap(allIngredientIds);
        Set<Long> categoryIds = recipes.stream()
                .map(Recipe::getCategoryId)
                .collect(Collectors.toSet());
        Map<Long, String> categoryNames = categoryIds.isEmpty()
                ? Map.of()
                : recipeCategoryMapper.selectBatchIds(categoryIds).stream()
                        .collect(Collectors.toMap(RecipeCategory::getId, RecipeCategory::getName));
        Set<Long> fridgeIds = items.stream()
                .map(FridgeItem::getIngredientId)
                .collect(Collectors.toSet());

        List<FridgeSuggestionVO> suggestions = new ArrayList<>();
        for (Recipe recipe : recipes) {
            List<RecipeIngredient> formula = byRecipe.getOrDefault(recipe.getId(), List.of());
            if (formula.isEmpty()) {
                continue;
            }
            Set<Long> matchedIds = new HashSet<>();
            List<String> missing = new ArrayList<>();
            for (RecipeIngredient row : formula) {
                if (fridgeIds.contains(row.getIngredientId())) {
                    matchedIds.add(row.getIngredientId());
                } else {
                    Ingredient ingredient = allIngredients.get(row.getIngredientId());
                    if (ingredient != null) {
                        missing.add(ingredient.getName());
                    }
                }
            }
            if (matchedIds.isEmpty()) {
                continue;
            }
            FridgeSuggestionVO vo = new FridgeSuggestionVO();
            vo.setRecipeId(recipe.getId());
            vo.setName(recipe.getName());
            vo.setCategory(categoryNames.getOrDefault(recipe.getCategoryId(), "其他"));
            vo.setImageUrl(recipe.getImageUrl());
            vo.setCookMinutes(recipe.getCookMinutes());
            vo.setMatched(matchedIds.size());
            vo.setTotal(formula.size());
            vo.setCoverage((int) Math.floor(matchedIds.size() * 100.0 / formula.size()));
            vo.setMissingIngredients(missing);
            suggestions.add(vo);
        }
        suggestions.sort(Comparator
                .comparing(FridgeSuggestionVO::getCoverage, Comparator.reverseOrder())
                .thenComparing(FridgeSuggestionVO::getMatched, Comparator.reverseOrder())
                .thenComparing(FridgeSuggestionVO::getTotal, Comparator.naturalOrder())
                .thenComparing(FridgeSuggestionVO::getRecipeId, Comparator.reverseOrder()));
        return suggestions.stream().limit(SUGGESTION_LIMIT).toList();
    }

    private FridgeItem requireItem(Long spaceId, Long id) {
        FridgeItem item = fridgeItemMapper.selectOne(new LambdaQueryWrapper<FridgeItem>()
                .eq(FridgeItem::getId, id)
                .eq(FridgeItem::getSpaceId, spaceId));
        if (item == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return item;
    }

    private Ingredient requireIngredient(Long spaceId, Long ingredientId) {
        Ingredient ingredient = ingredientMapper.selectOne(new LambdaQueryWrapper<Ingredient>()
                .eq(Ingredient::getId, ingredientId)
                .eq(Ingredient::getSpaceId, spaceId));
        if (ingredient == null || !"ENABLED".equals(ingredient.getStatus())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "食材不存在或已停用");
        }
        return ingredient;
    }

    private Map<Long, Ingredient> ingredientMap(Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return ingredientMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Ingredient::getId, Function.identity()));
    }

    private BigDecimal normalizeQuantity(BigDecimal quantity) {
        return quantity.setScale(2, RoundingMode.HALF_UP);
    }

    private String normalizeZone(String zone) {
        String normalized = zone == null || zone.isBlank()
                ? ZONE_REFRIGERATED
                : zone.trim().toUpperCase();
        if (!ZONES.contains(normalized)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "存放区只能是冷藏或冷冻");
        }
        return normalized;
    }

    private FridgeItemVO toVO(FridgeItem item, Ingredient ingredient, LocalDate today) {
        FridgeItemVO vo = new FridgeItemVO();
        vo.setId(item.getId());
        vo.setIngredientId(item.getIngredientId());
        vo.setName(ingredient == null ? "未知食材" : ingredient.getName());
        vo.setCategory(ingredient == null ? "OTHER" : ingredient.getCategory());
        vo.setZone(item.getZone() == null ? ZONE_REFRIGERATED : item.getZone());
        vo.setUnit(ingredient == null ? "" : ingredient.getUnit());
        vo.setQuantity(item.getQuantity());
        vo.setExpiryDate(item.getExpiryDate());
        if (item.getExpiryDate() == null) {
            vo.setDaysLeft(null);
            vo.setStatus("UNKNOWN");
            return vo;
        }
        long daysLeft = ChronoUnit.DAYS.between(today, item.getExpiryDate());
        vo.setDaysLeft(daysLeft);
        if (daysLeft < 0) {
            vo.setStatus("EXPIRED");
        } else if (daysLeft <= EXPIRING_DAYS) {
            vo.setStatus("EXPIRING");
        } else {
            vo.setStatus("FRESH");
        }
        return vo;
    }
}
