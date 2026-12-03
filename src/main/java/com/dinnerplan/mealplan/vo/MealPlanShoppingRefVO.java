package com.dinnerplan.mealplan.vo;

import lombok.Data;



@Data
public class MealPlanShoppingRefVO {

    private Long id;
    private String status;
    private Boolean stale;
    private Integer pendingCount;
    private Integer totalCount;
}
