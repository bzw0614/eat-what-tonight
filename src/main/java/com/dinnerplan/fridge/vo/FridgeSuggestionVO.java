package com.dinnerplan.fridge.vo;

import lombok.Data;

import java.util.List;

@Data
public class FridgeSuggestionVO {

    private Long recipeId;
    private String name;
    private String category;
    private String imageUrl;
    private Integer cookMinutes;
    private Integer matched;
    private Integer total;
    private Integer coverage;
    private List<String> missingIngredients;
}
