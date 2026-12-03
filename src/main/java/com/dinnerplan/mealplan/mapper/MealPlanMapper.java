package com.dinnerplan.mealplan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.mealplan.model.MealPlan;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;



@Mapper
public interface MealPlanMapper extends BaseMapper<MealPlan> {

    /**
     * 生成清单前锁定计划行，串行化并发生成。
     */
    @Select("SELECT * FROM meal_plan WHERE id = #{planId} AND space_id = #{spaceId} FOR UPDATE")
    MealPlan selectForUpdate(@Param("planId") Long planId, @Param("spaceId") Long spaceId);
}
