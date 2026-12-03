package com.dinnerplan.recipe.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dinnerplan.common.cache.CacheKeys;
import com.dinnerplan.common.cache.CacheService;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.recipe.dto.CreateRecipeCategoryRequest;
import com.dinnerplan.recipe.mapper.RecipeCategoryMapper;
import com.dinnerplan.recipe.mapper.RecipeMapper;
import com.dinnerplan.recipe.model.Recipe;
import com.dinnerplan.recipe.model.RecipeCategory;
import com.dinnerplan.recipe.vo.RecipeCategoryVO;
import com.dinnerplan.space.service.SpaceService;
import com.fasterxml.jackson.core.type.TypeReference;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;



@Service
@RequiredArgsConstructor
public class RecipeCategoryService {

    private static final List<DefaultCategory> DEFAULTS = List.of(
            new DefaultCategory("家常菜", 10),
            new DefaultCategory("荤菜", 20),
            new DefaultCategory("素菜", 30),
            new DefaultCategory("汤羹", 40),
            new DefaultCategory("主食", 50),
            new DefaultCategory("凉菜", 60),
            new DefaultCategory("其他", 70)
    );

    private static final int MAX_NAME_LENGTH = 8;

    private final RecipeCategoryMapper categoryMapper;
    private final RecipeMapper recipeMapper;
    private final SpaceService spaceService;
    private final CacheService cacheService;

    @Value("${app.redis.list-ttl-minutes:10}")
    private long listTtlMinutes;

    public List<RecipeCategoryVO> list(Long userId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        String cacheKey = CacheKeys.categories(spaceId);
        List<RecipeCategoryVO> cached = cacheService.get(cacheKey,
                new TypeReference<List<RecipeCategoryVO>>() {
                });
        if (cached != null) {
            return cached;
        }
        ensureDefaults(spaceId);
        List<RecipeCategoryVO> result = categoryMapper.selectList(new LambdaQueryWrapper<RecipeCategory>()
                        .eq(RecipeCategory::getSpaceId, spaceId)
                        .orderByAsc(RecipeCategory::getSort)
                        .orderByAsc(RecipeCategory::getId))
                .stream()
                .map(this::toVO)
                .toList();
        cacheService.set(cacheKey, result, Duration.ofMinutes(Math.max(1, listTtlMinutes)));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public RecipeCategoryVO create(Long userId, CreateRecipeCategoryRequest request) {
        Long spaceId = spaceService.requireSpaceId(userId);
        String name = normalizeName(request.getName());
        ensureDefaults(spaceId);

        Long exists = categoryMapper.selectCount(new LambdaQueryWrapper<RecipeCategory>()
                .eq(RecipeCategory::getSpaceId, spaceId)
                .eq(RecipeCategory::getName, name));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.INVALID_PARAM, "分类已存在");
        }

        RecipeCategory category = new RecipeCategory();
        category.setSpaceId(spaceId);
        category.setName(name);
        category.setSort(nextSort(spaceId));
        try {
            categoryMapper.insert(category);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.INVALID_PARAM, "分类已存在");
        }
        cacheService.deleteAfterCommit(CacheKeys.categories(spaceId));
        return toVO(category);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long id) {
        Long spaceId = spaceService.requireSpaceId(userId);
        RecipeCategory category = categoryMapper.selectById(id);
        if (category == null || !spaceId.equals(category.getSpaceId())) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }

        Long categoryCount = categoryMapper.selectCount(new LambdaQueryWrapper<RecipeCategory>()
                .eq(RecipeCategory::getSpaceId, spaceId));
        if (categoryCount != null && categoryCount <= 1) {
            throw new BizException(ErrorCode.INVALID_STATE, "至少保留一个分类");
        }

        Long usedCount = recipeMapper.selectCount(new LambdaQueryWrapper<Recipe>()
                .eq(Recipe::getSpaceId, spaceId)
                .eq(Recipe::getCategoryId, category.getId()));
        if (usedCount != null && usedCount > 0) {
            throw new BizException(ErrorCode.INVALID_STATE,
                    "该分类下还有菜品，请先移动或删除这些菜品");
        }
        categoryMapper.deleteById(id);
        cacheService.deleteAfterCommit(CacheKeys.categories(spaceId));
    }

    public RecipeCategory requireCategory(Long spaceId, String name) {
        ensureDefaults(spaceId);
        RecipeCategory category = categoryMapper.selectOne(new LambdaQueryWrapper<RecipeCategory>()
                .eq(RecipeCategory::getSpaceId, spaceId)
                .eq(RecipeCategory::getName, name));
        if (category == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "菜谱分类不存在");
        }
        return category;
    }

    public Long findCategoryId(Long spaceId, String name) {
        RecipeCategory category = categoryMapper.selectOne(new LambdaQueryWrapper<RecipeCategory>()
                .eq(RecipeCategory::getSpaceId, spaceId)
                .eq(RecipeCategory::getName, name));
        return category == null ? null : category.getId();
    }

    private void ensureDefaults(Long spaceId) {
        Long count = categoryMapper.selectCount(new LambdaQueryWrapper<RecipeCategory>()
                .eq(RecipeCategory::getSpaceId, spaceId));
        if (count != null && count > 0) {
            return;
        }
        for (DefaultCategory item : DEFAULTS) {
            RecipeCategory category = new RecipeCategory();
            category.setSpaceId(spaceId);
            category.setName(item.name());
            category.setSort(item.sort());
            try {
                categoryMapper.insert(category);
            } catch (DuplicateKeyException ignored) {
                // 并发初始化时另一个请求已经插入
            }
        }
    }

    private int nextSort(Long spaceId) {
        List<RecipeCategory> categories = categoryMapper.selectList(
                new LambdaQueryWrapper<RecipeCategory>()
                        .eq(RecipeCategory::getSpaceId, spaceId)
                        .orderByDesc(RecipeCategory::getSort)
                        .last("LIMIT 1"));
        return categories.isEmpty() ? 10 : categories.get(0).getSort() + 10;
    }

    private String normalizeName(String value) {
        String name = value == null ? "" : value.trim();
        int length = name.codePointCount(0, name.length());
        if (length < 1 || length > MAX_NAME_LENGTH) {
            throw new BizException(ErrorCode.INVALID_PARAM,
                    "分类名称必须为 1-" + MAX_NAME_LENGTH + " 个字");
        }
        return name;
    }

    private RecipeCategoryVO toVO(RecipeCategory category) {
        RecipeCategoryVO vo = new RecipeCategoryVO();
        vo.setId(category.getId());
        vo.setName(category.getName());
        vo.setSort(category.getSort());
        return vo;
    }

    private record DefaultCategory(String name, int sort) {
    }
}
