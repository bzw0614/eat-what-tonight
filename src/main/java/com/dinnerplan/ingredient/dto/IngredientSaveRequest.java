package com.dinnerplan.ingredient.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class IngredientSaveRequest {

    @NotBlank(message = "食材名称不能为空")
    @Size(max = 16, message = "食材名称不能超过 16 个字")
    private String name;

    @NotBlank(message = "食材分类不能为空")
    private String category;

    @NotBlank(message = "食材单位不能为空")
    private String unit;

    @NotNull(message = "pantry 不能为空")
    private Boolean pantry;
}
