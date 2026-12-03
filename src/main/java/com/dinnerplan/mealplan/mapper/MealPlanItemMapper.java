package com.dinnerplan.mealplan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.mealplan.model.MealPlanItem;
import org.apache.ibatis.annotations.Mapper;



@Mapper
public interface MealPlanItemMapper extends BaseMapper<MealPlanItem> {
}
