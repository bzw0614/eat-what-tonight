package com.dinnerplan.shopping.domain;

import java.util.List;



/**
 * 一道菜在计划中的配方，baseServings 为该菜谱的基准人数。
 */
public record RecipeFormula(Integer baseServings, List<FormulaLine> lines) {
}
