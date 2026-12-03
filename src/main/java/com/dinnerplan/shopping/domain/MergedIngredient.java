package com.dinnerplan.shopping.domain;

import java.math.BigDecimal;



/**
 * 合并后的标准食材需求。
 */
public record MergedIngredient(
        Long ingredientId,
        String name,
        String category,
        String unit,
        boolean pantry,
        BigDecimal requiredQty
) {
}
