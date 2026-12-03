package com.dinnerplan.recipe.vo;

import lombok.Data;



@Data
public class RecipeCardVO {

    private Long id;
    private String name;
    private String category;
    private String imageUrl;
    private Integer cookMinutes;
    private Integer baseServings;
    private String status;
    private Integer ingredientCount;
}
