package com.dinnerplan.mealplan.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;



@Data
public class MealPlanDetailVO {

    private Long id;
    private LocalDate planDate;
    private Integer servings;
    private String status;
    private String remark;
    private Integer version;
    private Integer totalCookMinutes;
    private List<MealPlanItemVO> items;
    private MealPlanShoppingRefVO shoppingList;
    private LocalDateTime confirmedAt;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
