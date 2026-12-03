package com.dinnerplan.mealplan.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;



@Data
public class PlanItemRequest {

    @NotNull(message = "recipeId 不能为空")
    private Long recipeId;
}
