package com.dinnerplan.recipe.vo;

import java.util.List;
import lombok.Data;



@Data
public class RecipeDetailVO {

    private Long id;
    private String name;
    private String category;
    private String imageUrl;
    private Integer cookMinutes;
    private Integer baseServings;
    private String status;
    private String description;
    private List<RecipeIngredientVO> ingredients;
    private List<RecipeStepVO> steps;
}
