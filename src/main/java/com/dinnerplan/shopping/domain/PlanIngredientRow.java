package com.dinnerplan.shopping.domain;

import java.math.BigDecimal;
import lombok.Data;



/**
 * 生成清单时的联表查询行（唯一供 mapper 使用，不进 VO）。
 */
@Data
public class PlanIngredientRow {

    private Long recipeId;
    private Integer baseServings;
    private Long ingredientId;
    private String name;
    private String category;
    private String unit;
    private Boolean pantry;
    private BigDecimal quantity;
}
