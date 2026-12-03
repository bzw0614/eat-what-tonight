package com.dinnerplan.recipe.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.Data;



@Data
public class RecipeIngredientRequest {

    @NotNull(message = "ingredientId 不能为空")
    private Long ingredientId;

    @NotNull(message = "quantity 不能为空")
    @DecimalMin(value = "0.01", message = "食材数量必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "食材数量最多 8 位整数、2 位小数")
    private BigDecimal quantity;
}
