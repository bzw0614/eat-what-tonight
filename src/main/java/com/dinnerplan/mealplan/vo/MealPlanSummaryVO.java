package com.dinnerplan.mealplan.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;



@Data
public class MealPlanSummaryVO {

    private Long id;
    private LocalDate planDate;
    private Integer servings;
    private String status;
    private List<String> recipeNames;
    private Integer recipeCount;
    private Integer totalCookMinutes;
    private LocalDateTime createdAt;
}
