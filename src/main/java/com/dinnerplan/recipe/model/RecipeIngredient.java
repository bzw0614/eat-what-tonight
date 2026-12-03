package com.dinnerplan.recipe.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import lombok.Data;



/**
 * 菜谱配方实体，对应表 {@code recipe_ingredient}。
 *
 * <p>表示某道菜在基准人数（recipe.base_servings）下需要的一种标准食材及数量。
 * {@code (recipe_id, ingredient_id)} 唯一，避免同一菜谱重复配置同一食材；
 * 生成采购清单时会按 ingredient_id 跨菜谱合并数量。</p>
 */
@Data
@TableName("recipe_ingredient")
public class RecipeIngredient {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long recipeId;
    private Long ingredientId;
    private BigDecimal quantity;
    private Integer sort;
}
