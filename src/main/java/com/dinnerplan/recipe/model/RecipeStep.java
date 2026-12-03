package com.dinnerplan.recipe.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 菜谱烹饪步骤，对应表 {@code recipe_step}。
 */
@Data
@TableName("recipe_step")
public class RecipeStep {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long recipeId;
    private Integer stepNo;
    private String content;
}
