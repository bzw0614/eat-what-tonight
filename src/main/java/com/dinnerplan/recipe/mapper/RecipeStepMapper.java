package com.dinnerplan.recipe.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.recipe.model.RecipeStep;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RecipeStepMapper extends BaseMapper<RecipeStep> {
}
