package com.dinnerplan.mealplan.vo;

import lombok.Data;



@Data
public class MealPlanItemVO {

    private Long id;
    private Long recipeId;
    private String name;
    private String imageUrl;
    private String category;
    private Integer cookMinutes;
    private Integer baseServings;
    private Integer sort;
}
