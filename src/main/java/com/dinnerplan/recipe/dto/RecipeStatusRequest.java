package com.dinnerplan.recipe.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;



@Data
public class RecipeStatusRequest {

    @NotBlank(message = "status 不能为空")
    @Pattern(regexp = "ENABLED|DISABLED", message = "status 只能是 ENABLED 或 DISABLED")
    private String status;
}
