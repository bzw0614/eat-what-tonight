package com.dinnerplan.recipe.vo;

import java.math.BigDecimal;
import lombok.Data;



@Data
public class RecipeIngredientVO {

    private Long ingredientId;
    private String name;
    private String category;
    private BigDecimal quantity;
    private String unit;
    private Boolean pantry;
}
