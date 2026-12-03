package com.dinnerplan.mealplan.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 晚餐计划实体，对应表 {@code meal_plan}，是“计划”聚合的根。
 *
 * <p>一个空间同一天最多一份计划（space_id + plan_date 唯一）。状态流转：
 * DRAFT → CONFIRMED → COMPLETED，CONFIRMED 可以撤回为 DRAFT；确认、撤回、完成和删除
 * 的规则由 {@code MealPlanService} 控制。version 用于乐观锁，每次写操作 +1；
 * 清单的 plan_version 与之不一致时表示清单已过期（stale）。</p>
 */
@Data
@TableName("meal_plan")
public class MealPlan {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spaceId;
    private LocalDate planDate;
    private Integer servings;
    private String status;
    private String remark;
    private Integer version;
    private LocalDateTime confirmedAt;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
