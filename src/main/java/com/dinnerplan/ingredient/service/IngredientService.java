package com.dinnerplan.ingredient.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dinnerplan.common.cache.CacheKeys;
import com.dinnerplan.common.cache.CacheService;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.fridge.mapper.FridgeItemMapper;
import com.dinnerplan.fridge.model.FridgeItem;
import com.dinnerplan.ingredient.dto.IngredientSaveRequest;
import com.dinnerplan.ingredient.mapper.IngredientMapper;
import com.dinnerplan.ingredient.model.Ingredient;
import com.dinnerplan.ingredient.vo.IngredientVO;
import com.dinnerplan.recipe.mapper.RecipeIngredientMapper;
import com.dinnerplan.recipe.model.RecipeIngredient;
import com.dinnerplan.shopping.mapper.ShoppingListItemMapper;
import com.dinnerplan.shopping.model.ShoppingListItem;
import com.dinnerplan.space.service.SpaceService;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class IngredientService {

    private static final Set<String> CATEGORIES = Set.of(
            "VEGETABLE", "MEAT", "SEAFOOD", "EGG_DAIRY", "STAPLE", "SEASONING", "OTHER");
    private static final Set<String> UNITS = Set.of(
            "克", "毫升", "个", "根", "颗", "把", "袋", "盒", "片", "块", "条");

    private final IngredientMapper ingredientMapper;
    private final RecipeIngredientMapper recipeIngredientMapper;
    private final ShoppingListItemMapper shoppingListItemMapper;
    private final FridgeItemMapper fridgeItemMapper;
    private final SpaceService spaceService;
    private final CacheService cacheService;

    @Value("${app.redis.list-ttl-minutes:10}")
    private long listTtlMinutes;

    public List<IngredientVO> list(Long userId, String keyword, String category) {
        Long spaceId = spaceService.requireSpaceId(userId);
        boolean cacheable = (keyword == null || keyword.isBlank())
                && (category == null || category.isBlank());
        String cacheKey = cacheable ? CacheKeys.ingredients(spaceId) : null;
        if (cacheable) {
            List<IngredientVO> cached = cacheService.get(cacheKey,
                    new TypeReference<List<IngredientVO>>() {
                    });
            if (cached != null) {
                return cached;
            }
        }
        LambdaQueryWrapper<Ingredient> query = new LambdaQueryWrapper<Ingredient>()
                .eq(Ingredient::getSpaceId, spaceId)
                .eq(Ingredient::getStatus, "ENABLED")
                .orderByAsc(Ingredient::getSort)
                .orderByAsc(Ingredient::getId);
        if (keyword != null && !keyword.isBlank()) {
            query.like(Ingredient::getName, keyword.trim());
        }
        if (category != null && !category.isBlank()) {
            query.eq(Ingredient::getCategory, category.trim());
        }
        List<IngredientVO> result = ingredientMapper.selectList(query).stream().map(this::toVO).toList();
        if (cacheable) {
            cacheService.set(cacheKey, result, Duration.ofMinutes(Math.max(1, listTtlMinutes)));
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public IngredientVO create(Long userId, IngredientSaveRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        String name = validateName(request.getName());
        String category = validateCategory(request.getCategory());
        String unit = validateUnit(request.getUnit());
        ensureNameAvailable(name, spaceId, null);

        Ingredient ingredient = new Ingredient();
        ingredient.setSpaceId(spaceId);
        ingredient.setName(name);
        ingredient.setCategory(category);
        ingredient.setUnit(unit);
        ingredient.setPantry(Boolean.TRUE.equals(request.getPantry()));
        ingredient.setStatus("ENABLED");
        ingredient.setSort(nextSort(spaceId));
        ingredientMapper.insert(ingredient);
        cacheService.deleteAfterCommit(CacheKeys.ingredients(spaceId));
        return toVO(ingredient);
    }

    @Transactional(rollbackFor = Exception.class)
    public IngredientVO update(Long userId, Long id, IngredientSaveRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        Ingredient existing = requireIngredient(spaceId, id);
        String name = validateName(request.getName());
        String category = validateCategory(request.getCategory());
        String unit = validateUnit(request.getUnit());
        ensureNameAvailable(name, spaceId, id);
        if (!Objects.equals(existing.getUnit(), unit)) {
            ensureUnitChangeAllowed(id);
        }

        ingredientMapper.update(null, new LambdaUpdateWrapper<Ingredient>()
                .eq(Ingredient::getId, id)
                .set(Ingredient::getName, name)
                .set(Ingredient::getCategory, category)
                .set(Ingredient::getUnit, unit)
                .set(Ingredient::getPantry, Boolean.TRUE.equals(request.getPantry())));
        existing.setName(name);
        existing.setCategory(category);
        existing.setUnit(unit);
        existing.setPantry(Boolean.TRUE.equals(request.getPantry()));
        cacheService.deleteAfterCommit(CacheKeys.ingredients(spaceId));
        return toVO(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long id) {
        Long spaceId = spaceService.requireSpaceId(userId);
        requireIngredient(spaceId, id);

        Long recipeRefs = recipeIngredientMapper.selectCount(new LambdaQueryWrapper<RecipeIngredient>()
                .eq(RecipeIngredient::getIngredientId, id));
        if (recipeRefs != null && recipeRefs > 0) {
            throw new BizException(ErrorCode.INVALID_STATE, "该食材已被菜谱使用，不能删除");
        }
        Long shoppingRefs = shoppingListItemMapper.selectCount(new LambdaQueryWrapper<ShoppingListItem>()
                .eq(ShoppingListItem::getIngredientId, id));
        if (shoppingRefs != null && shoppingRefs > 0) {
            throw new BizException(ErrorCode.INVALID_STATE, "该食材已被采购清单使用，不能删除");
        }
        Long fridgeRefs = fridgeItemMapper.selectCount(new LambdaQueryWrapper<FridgeItem>()
                .eq(FridgeItem::getIngredientId, id));
        if (fridgeRefs != null && fridgeRefs > 0) {
            throw new BizException(ErrorCode.INVALID_STATE, "该食材还在冰箱里，不能删除");
        }
        ingredientMapper.deleteById(id);
        cacheService.deleteAfterCommit(CacheKeys.ingredients(spaceId));
    }

    private Ingredient requireIngredient(Long spaceId, Long id) {
        Ingredient ingredient = ingredientMapper.selectOne(new LambdaQueryWrapper<Ingredient>()
                .eq(Ingredient::getId, id)
                .eq(Ingredient::getSpaceId, spaceId));
        if (ingredient == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return ingredient;
    }

    private void ensureNameAvailable(String name, Long spaceId, Long excludeId) {
        LambdaQueryWrapper<Ingredient> query = new LambdaQueryWrapper<Ingredient>()
                .eq(Ingredient::getSpaceId, spaceId)
                .eq(Ingredient::getName, name);
        if (excludeId != null) {
            query.ne(Ingredient::getId, excludeId);
        }
        Long count = ingredientMapper.selectCount(query);
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.INVALID_PARAM, "食材名称已存在");
        }
    }

    private void ensureUnitChangeAllowed(Long ingredientId) {
        Long recipeRefs = recipeIngredientMapper.selectCount(new LambdaQueryWrapper<RecipeIngredient>()
                .eq(RecipeIngredient::getIngredientId, ingredientId));
        Long shoppingRefs = shoppingListItemMapper.selectCount(new LambdaQueryWrapper<ShoppingListItem>()
                .eq(ShoppingListItem::getIngredientId, ingredientId));
        Long fridgeRefs = fridgeItemMapper.selectCount(new LambdaQueryWrapper<FridgeItem>()
                .eq(FridgeItem::getIngredientId, ingredientId));
        if ((recipeRefs != null && recipeRefs > 0)
                || (shoppingRefs != null && shoppingRefs > 0)
                || (fridgeRefs != null && fridgeRefs > 0)) {
            throw new BizException(ErrorCode.INVALID_STATE, "食材已被引用，不能修改单位");
        }
    }

    private String validateName(String value) {
        String name = value == null ? "" : value.trim();
        int length = name.codePointCount(0, name.length());
        if (length < 1 || length > 16) {
            throw new BizException(ErrorCode.INVALID_PARAM, "食材名称必须为 1-16 个字");
        }
        return name;
    }

    private String validateCategory(String value) {
        String category = value == null ? "" : value.trim();
        if (!CATEGORIES.contains(category)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "食材分类不合法");
        }
        return category;
    }

    private String validateUnit(String value) {
        String unit = value == null ? "" : value.trim();
        if (!UNITS.contains(unit)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "食材单位不合法");
        }
        return unit;
    }

    private int nextSort(Long spaceId) {
        List<Ingredient> list = ingredientMapper.selectList(new LambdaQueryWrapper<Ingredient>()
                .eq(Ingredient::getSpaceId, spaceId)
                .orderByDesc(Ingredient::getSort)
                .last("LIMIT 1"));
        return list.isEmpty() ? 10 : list.get(0).getSort() + 10;
    }

    private IngredientVO toVO(Ingredient item) {
        IngredientVO vo = new IngredientVO();
        vo.setId(item.getId());
        vo.setName(item.getName());
        vo.setCategory(item.getCategory());
        vo.setUnit(item.getUnit());
        vo.setPantry(Boolean.TRUE.equals(item.getPantry()));
        return vo;
    }
}
