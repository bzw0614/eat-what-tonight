package com.dinnerplan.ingredient.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.ingredient.model.Ingredient;
import org.apache.ibatis.annotations.Mapper;



@Mapper
public interface IngredientMapper extends BaseMapper<Ingredient> {
}
