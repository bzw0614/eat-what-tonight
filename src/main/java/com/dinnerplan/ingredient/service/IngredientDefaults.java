package com.dinnerplan.ingredient.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dinnerplan.ingredient.mapper.IngredientMapper;
import com.dinnerplan.ingredient.model.Ingredient;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 为新空间初始化一套默认食材。
 * 不依赖 SpaceService，避免与 IngredientService 形成循环依赖。
 */
@Component
@RequiredArgsConstructor
public class IngredientDefaults {

    private static final List<DefaultIngredient> DEFAULTS = List.of(
            new DefaultIngredient("番茄", "VEGETABLE", "克", false, 10),
            new DefaultIngredient("鸡蛋", "EGG_DAIRY", "个", false, 20),
            new DefaultIngredient("牛腩", "MEAT", "克", false, 30),
            new DefaultIngredient("姜", "SEASONING", "克", false, 40),
            new DefaultIngredient("食用油", "SEASONING", "毫升", true, 50),
            new DefaultIngredient("盐", "SEASONING", "克", true, 60),
            new DefaultIngredient("白糖", "SEASONING", "克", true, 70),
            new DefaultIngredient("生抽", "SEASONING", "毫升", true, 80),
            new DefaultIngredient("西兰花", "VEGETABLE", "克", false, 90),
            new DefaultIngredient("蒜", "SEASONING", "克", false, 100),
            new DefaultIngredient("土豆", "VEGETABLE", "个", false, 110),
            new DefaultIngredient("鸡翅", "MEAT", "个", false, 120),
            new DefaultIngredient("可乐", "OTHER", "毫升", false, 130),
            new DefaultIngredient("青椒", "VEGETABLE", "个", false, 140),
            new DefaultIngredient("猪肉", "MEAT", "克", false, 150),
            new DefaultIngredient("豆腐", "OTHER", "块", false, 160),
            new DefaultIngredient("葱", "SEASONING", "根", false, 170),
            new DefaultIngredient("大米", "STAPLE", "克", false, 180),
            new DefaultIngredient("虾仁", "SEAFOOD", "克", false, 190),
            new DefaultIngredient("料酒", "SEASONING", "毫升", true, 200),
            new DefaultIngredient("醋", "SEASONING", "毫升", true, 210)
    );

    private final IngredientMapper ingredientMapper;

    public void seed(Long spaceId) {
        Long count = ingredientMapper.selectCount(new LambdaQueryWrapper<Ingredient>()
                .eq(Ingredient::getSpaceId, spaceId));
        if (count != null && count > 0) {
            return;
        }
        for (DefaultIngredient item : DEFAULTS) {
            Ingredient ingredient = new Ingredient();
            ingredient.setSpaceId(spaceId);
            ingredient.setName(item.name());
            ingredient.setCategory(item.category());
            ingredient.setUnit(item.unit());
            ingredient.setPantry(item.pantry());
            ingredient.setStatus("ENABLED");
            ingredient.setSort(item.sort());
            try {
                ingredientMapper.insert(ingredient);
            } catch (DuplicateKeyException ignored) {
                // 并发初始化时另一请求已插入同名食材
            }
        }
    }

    private record DefaultIngredient(String name, String category, String unit,
                                     boolean pantry, int sort) {
    }
}
