package com.dinnerplan.recipe.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dinnerplan.common.api.PageResult;
import com.dinnerplan.common.constant.Limits;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.common.util.PageUtils;
import com.dinnerplan.ingredient.mapper.IngredientMapper;
import com.dinnerplan.ingredient.model.Ingredient;
import com.dinnerplan.mealplan.mapper.MealPlanItemMapper;
import com.dinnerplan.mealplan.model.MealPlanItem;
import com.dinnerplan.recipe.dto.RecipeIngredientRequest;
import com.dinnerplan.recipe.dto.RecipeStepRequest;
import com.dinnerplan.recipe.dto.SaveRecipeRequest;
import com.dinnerplan.recipe.mapper.RecipeIngredientMapper;
import com.dinnerplan.recipe.mapper.RecipeMapper;
import com.dinnerplan.recipe.mapper.RecipeStepMapper;
import com.dinnerplan.recipe.model.Recipe;
import com.dinnerplan.recipe.model.RecipeIngredient;
import com.dinnerplan.recipe.model.RecipeStep;
import com.dinnerplan.recipe.vo.RecipeCardVO;
import com.dinnerplan.recipe.vo.RecipeDetailVO;
import com.dinnerplan.recipe.vo.RecipeStepVO;
import com.dinnerplan.space.service.SpaceService;
import com.dinnerplan.upload.service.CoverStorageService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;



@Slf4j
@Service
@RequiredArgsConstructor
public class RecipeService {

    private final RecipeMapper recipeMapper;
    private final RecipeIngredientMapper recipeIngredientMapper;
    private final RecipeStepMapper recipeStepMapper;
    private final RecipeCategoryService categoryService;
    private final IngredientMapper ingredientMapper;
    private final MealPlanItemMapper mealPlanItemMapper;
    private final SpaceService spaceService;
    private final CoverStorageService coverStorageService;

    public PageResult<RecipeCardVO> list(Long userId, String category, String keyword,
                                         Integer page, Integer size) {
        Long spaceId = spaceService.requireSpaceId(userId);
        int pageNo = PageUtils.normalizePage(page);
        int pageSize = PageUtils.normalizeSize(size);
        String normalizedCategory = blankToNull(category);
        String normalizedKeyword = blankToNull(keyword);
        Long categoryId = null;
        if (normalizedCategory != null) {
            categoryId = categoryService.findCategoryId(spaceId, normalizedCategory);
            if (categoryId == null) {
                return PageResult.of(List.of(), 0, pageNo, pageSize);
            }
        }
        List<RecipeCardVO> records = recipeMapper.selectCards(spaceId, categoryId,
                normalizedKeyword, PageUtils.offset(pageNo, pageSize), pageSize);
        long total = recipeMapper.countCards(spaceId, categoryId, normalizedKeyword);
        return PageResult.of(records, total, pageNo, pageSize);
    }

    public RecipeDetailVO detail(Long userId, Long recipeId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        return loadDetail(recipeId, spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public RecipeDetailVO create(Long userId, SaveRecipeRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        Long categoryId = validateCategory(spaceId, request.getCategory());
        List<RecipeIngredientRequest> ingredients = validateIngredients(spaceId, request.getIngredients());
        List<RecipeStepRequest> steps = validateSteps(request.getSteps());

        Recipe recipe = new Recipe();
        recipe.setSpaceId(spaceId);
        recipe.setName(request.getName().trim());
        recipe.setCategoryId(categoryId);
        recipe.setImageUrl(coverStorageService.validateRecipeImage(spaceId, request.getImageUrl()));
        recipe.setCookMinutes(request.getCookMinutes());
        recipe.setBaseServings(request.getBaseServings());
        recipe.setDescription(blankToNull(request.getDescription()));
        recipe.setStatus("ENABLED");
        recipeMapper.insert(recipe);

        replaceIngredients(recipe.getId(), ingredients);
        replaceSteps(recipe.getId(), steps);
        log.info("创建菜谱: recipeId={}, spaceId={}", recipe.getId(), spaceId);
        return loadDetail(recipe.getId(), spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public RecipeDetailVO update(Long userId, Long recipeId, SaveRecipeRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        Recipe existingRecipe = requireOwnedCustomRecipe(recipeId, spaceId);
        Long categoryId = validateCategory(spaceId, request.getCategory());
        List<RecipeIngredientRequest> ingredients = validateIngredients(spaceId, request.getIngredients());
        List<RecipeStepRequest> steps = request.getSteps() == null
                ? null : validateSteps(request.getSteps());
        String newImageUrl = coverStorageService.validateRecipeImage(spaceId, request.getImageUrl());

        recipeMapper.update(null, new LambdaUpdateWrapper<Recipe>()
                .eq(Recipe::getId, recipeId)
                .eq(Recipe::getSpaceId, spaceId)
                .set(Recipe::getName, request.getName().trim())
                .set(Recipe::getCategoryId, categoryId)
                .set(Recipe::getImageUrl, newImageUrl)
                .set(Recipe::getCookMinutes, request.getCookMinutes())
                .set(Recipe::getBaseServings, request.getBaseServings())
                .set(Recipe::getDescription, blankToNull(request.getDescription())));
        if (existingRecipe.getImageUrl() != null
                && !existingRecipe.getImageUrl().equals(newImageUrl)) {
            coverStorageService.deleteAfterCommit(spaceId, existingRecipe.getImageUrl());
        }
        replaceIngredients(recipeId, ingredients);
        if (steps != null) {
            replaceSteps(recipeId, steps);
        }
        return loadDetail(recipeId, spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public RecipeDetailVO updateStatus(Long userId, Long recipeId, String status) {
        Long spaceId = spaceService.requireSpaceId(userId);
        requireOwnedCustomRecipe(recipeId, spaceId);
        if (!"ENABLED".equals(status) && !"DISABLED".equals(status)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "status 只能是 ENABLED 或 DISABLED");
        }
        recipeMapper.update(null, new LambdaUpdateWrapper<Recipe>()
                .eq(Recipe::getId, recipeId)
                .set(Recipe::getStatus, status));
        log.info("更新自建菜谱状态: recipeId={}, status={}", recipeId, status);
        return loadDetail(recipeId, spaceId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long recipeId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        Recipe existingRecipe = requireOwnedCustomRecipe(recipeId, spaceId);

        Long usedCount = mealPlanItemMapper.selectCount(new LambdaQueryWrapper<MealPlanItem>()
                .eq(MealPlanItem::getRecipeId, recipeId));
        if (usedCount != null && usedCount > 0) {
            throw new BizException(ErrorCode.INVALID_STATE,
                    "该菜品已被菜单使用，请先从菜单中移除，或改为停用");
        }

        try {
            recipeMapper.deleteById(recipeId);
        } catch (DataIntegrityViolationException e) {
            // 防止检查后被并发加入菜单，仍由数据库外键兜底
            throw new BizException(ErrorCode.INVALID_STATE,
                    "该菜品已被菜单使用，请先从菜单中移除，或改为停用");
        }
        coverStorageService.deleteAfterCommit(spaceId, existingRecipe.getImageUrl());
        log.info("删除自建菜谱: recipeId={}, spaceId={}", recipeId, spaceId);
    }

    public List<RecipeCardVO> recommend(Long userId, Integer count, Integer recentDays) {
        Long spaceId = spaceService.requireSpaceId(userId);
        int want = count == null ? Limits.RECOMMEND_DEFAULT : count;
        int days = recentDays == null ? 7 : recentDays;
        if (want < Limits.RECOMMEND_MIN || want > Limits.RECOMMEND_MAX) {
            throw new BizException(ErrorCode.INVALID_PARAM,
                    "count 必须在 " + Limits.RECOMMEND_MIN + "-" + Limits.RECOMMEND_MAX + " 之间");
        }
        if (days < 0 || days > 30) {
            throw new BizException(ErrorCode.INVALID_PARAM, "recentDays 必须在 0-30 之间");
        }

        List<Long> recentRecipeIds = days == 0
                ? new ArrayList<>()
                : recipeMapper.selectRecentRecipeIds(spaceId, days);
        List<RecipeCardVO> result = new ArrayList<>(
                recipeMapper.selectRecommendCards(spaceId, recentRecipeIds, want));

        // 候选不足时用最近菜谱补足，但同一请求内不重复
        if (result.size() < want) {
            Set<Long> picked = new HashSet<>();
            result.forEach(card -> picked.add(card.getId()));
            List<RecipeCardVO> fill = recipeMapper.selectRecommendCards(spaceId,
                    new ArrayList<>(picked), want - result.size());
            result.addAll(fill);
        }
        return result;
    }

    private RecipeDetailVO loadDetail(Long recipeId, Long spaceId) {
        RecipeDetailVO detail = recipeMapper.selectDetail(recipeId, spaceId);
        if (detail == null) {
            log.warn("菜谱不可见或不存在: recipeId={}, spaceId={}", recipeId, spaceId);
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        detail.setIngredients(recipeMapper.selectIngredients(recipeId));
        detail.setSteps(loadSteps(recipeId));
        return detail;
    }

    private List<RecipeStepVO> loadSteps(Long recipeId) {
        return recipeStepMapper.selectList(new LambdaQueryWrapper<RecipeStep>()
                        .eq(RecipeStep::getRecipeId, recipeId)
                        .orderByAsc(RecipeStep::getStepNo)
                        .orderByAsc(RecipeStep::getId))
                .stream()
                .map(step -> {
                    RecipeStepVO vo = new RecipeStepVO();
                    vo.setId(step.getId());
                    vo.setStepNo(step.getStepNo());
                    vo.setContent(step.getContent());
                    return vo;
                })
                .toList();
    }

    private Recipe requireOwnedCustomRecipe(Long recipeId, Long spaceId) {
        Recipe recipe = recipeMapper.selectById(recipeId);
        if (recipe == null || !spaceId.equals(recipe.getSpaceId())) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return recipe;
    }

    private Long validateCategory(Long spaceId, String category) {
        String normalized = blankToNull(category);
        if (normalized == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "菜谱分类不能为空");
        }
        return categoryService.requireCategory(spaceId, normalized).getId();
    }

    private List<RecipeIngredientRequest> validateIngredients(Long spaceId,
                                                               List<RecipeIngredientRequest> ingredients) {
        if (ingredients == null || ingredients.isEmpty()
                || ingredients.size() > Limits.MAX_RECIPE_INGREDIENTS) {
            throw new BizException(ErrorCode.INVALID_PARAM,
                    "食材数量必须在 " + Limits.MIN_RECIPE_INGREDIENTS + "-"
                            + Limits.MAX_RECIPE_INGREDIENTS + " 之间");
        }
        LinkedHashSet<Long> ingredientIds = new LinkedHashSet<>();
        for (RecipeIngredientRequest ingredient : ingredients) {
            if (ingredient == null || ingredient.getIngredientId() == null) {
                throw new BizException(ErrorCode.INVALID_PARAM, "ingredientId 不能为空");
            }
            if (!ingredientIds.add(ingredient.getIngredientId())) {
                throw new BizException(ErrorCode.INVALID_PARAM, "同一食材不能重复添加");
            }
            BigDecimal quantity = ingredient.getQuantity();
            if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BizException(ErrorCode.INVALID_PARAM, "食材数量必须大于 0");
            }
        }
        Long count = ingredientMapper.selectCount(new LambdaQueryWrapper<Ingredient>()
                .eq(Ingredient::getSpaceId, spaceId)
                .in(Ingredient::getId, ingredientIds)
                .eq(Ingredient::getStatus, "ENABLED"));
        if (count == null || count != ingredientIds.size()) {
            throw new BizException(ErrorCode.NOT_FOUND, "食材不存在或已停用");
        }
        return ingredients;
    }

    private void replaceIngredients(Long recipeId, List<RecipeIngredientRequest> ingredients) {
        recipeIngredientMapper.delete(new LambdaQueryWrapper<RecipeIngredient>()
                .eq(RecipeIngredient::getRecipeId, recipeId));
        for (int i = 0; i < ingredients.size(); i++) {
            RecipeIngredientRequest request = ingredients.get(i);
            RecipeIngredient entity = new RecipeIngredient();
            entity.setRecipeId(recipeId);
            entity.setIngredientId(request.getIngredientId());
            entity.setQuantity(request.getQuantity());
            entity.setSort(i);
            recipeIngredientMapper.insert(entity);
        }
    }

    private List<RecipeStepRequest> validateSteps(List<RecipeStepRequest> steps) {
        if (steps == null || steps.isEmpty()) {
            return List.of();
        }
        if (steps.size() > Limits.MAX_RECIPE_STEPS) {
            throw new BizException(ErrorCode.INVALID_PARAM,
                    "步骤不能超过 " + Limits.MAX_RECIPE_STEPS + " 步");
        }
        List<RecipeStepRequest> normalized = new ArrayList<>();
        for (RecipeStepRequest step : steps) {
            if (step == null || step.getContent() == null || step.getContent().isBlank()) {
                // 步骤是可选的；空行直接忽略，允许只保存食材
                continue;
            }
            String content = step.getContent().trim();
            if (content.length() > Limits.MAX_RECIPE_STEP_LENGTH) {
                throw new BizException(ErrorCode.INVALID_PARAM, "步骤内容不能超过 500 个字");
            }
            RecipeStepRequest item = new RecipeStepRequest();
            item.setContent(content);
            normalized.add(item);
        }
        return normalized;
    }

    private void replaceSteps(Long recipeId, List<RecipeStepRequest> steps) {
        recipeStepMapper.delete(new LambdaQueryWrapper<RecipeStep>()
                .eq(RecipeStep::getRecipeId, recipeId));
        if (steps == null) {
            return;
        }
        for (int i = 0; i < steps.size(); i++) {
            RecipeStep entity = new RecipeStep();
            entity.setRecipeId(recipeId);
            entity.setStepNo(i + 1);
            entity.setContent(steps.get(i).getContent());
            recipeStepMapper.insert(entity);
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
