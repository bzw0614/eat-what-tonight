package com.dinnerplan.shopping.domain;

import java.math.BigDecimal;



/**
 * 菜谱配方中的一行（基准人数下的数量）。
 */
public record FormulaLine(
        Long ingredientId,
        String name,
        String category,
        String unit,
        boolean pantry,
        BigDecimal quantity
) {
}
