package com.dinnerplan.recipe.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.recipe.model.RecipeIngredient;
import org.apache.ibatis.annotations.Mapper;



@Mapper
public interface RecipeIngredientMapper extends BaseMapper<RecipeIngredient> {
}
