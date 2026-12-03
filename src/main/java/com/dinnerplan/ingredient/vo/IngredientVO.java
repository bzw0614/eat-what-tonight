package com.dinnerplan.ingredient.vo;

import lombok.Data;



@Data
public class IngredientVO {

    private Long id;
    private String name;
    private String category;
    private String unit;
    private Boolean pantry;
}
