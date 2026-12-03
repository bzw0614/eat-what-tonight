package com.dinnerplan.recipe.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.recipe.model.RecipeCategory;
import org.apache.ibatis.annotations.Mapper;



@Mapper
public interface RecipeCategoryMapper extends BaseMapper<RecipeCategory> {
}
