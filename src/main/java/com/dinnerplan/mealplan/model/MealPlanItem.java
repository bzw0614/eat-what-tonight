package com.dinnerplan.mealplan.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 计划菜品实体，对应表 {@code meal_plan_item}。
 *
 * <p>表示晚餐计划中包含的一道菜，通过 sort 保持用户选择顺序；
 * {@code (plan_id, recipe_id)} 唯一，防止同一计划重复添加同一道菜。
 * 删除计划时由数据库外键级联删除。</p>
 */
@Data
@TableName("meal_plan_item")
public class MealPlanItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long planId;
    private Long recipeId;
    private Integer sort;
    private LocalDateTime createdAt;
}
