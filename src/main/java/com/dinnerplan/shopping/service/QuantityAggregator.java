package com.dinnerplan.shopping.service;

import com.dinnerplan.common.constant.UnitType;
import com.dinnerplan.shopping.domain.FormulaLine;
import com.dinnerplan.shopping.domain.MergedIngredient;
import com.dinnerplan.shopping.domain.RecipeFormula;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;



/**
 * 纯计算：配方数量 × 计划人数 ÷ 基准人数，按 ingredientId 合并，
 * 计数单位向上取整，计量单位 HALF_UP 保留 2 位（BR-01/BR-03）。
 * 不依赖 Spring / 数据库，便于单元测试。
 */
public final class QuantityAggregator {

    private static final int SCALE = 4;

    private QuantityAggregator() {
    }

    public static List<MergedIngredient> aggregate(int servings, List<RecipeFormula> formulas) {
        Map<Long, Accumulator> accumulatorMap = new LinkedHashMap<>();
        BigDecimal planServings = BigDecimal.valueOf(servings);

        for (RecipeFormula formula : formulas) {
            if (formula.lines() == null || formula.lines().isEmpty()) {
                continue;
            }
            BigDecimal baseServings = BigDecimal.valueOf(formula.baseServings());
            BigDecimal scale = planServings.divide(baseServings, SCALE, RoundingMode.HALF_UP);
            for (FormulaLine line : formula.lines()) {
                BigDecimal lineQty = line.quantity().multiply(scale).setScale(SCALE, RoundingMode.HALF_UP);
                Accumulator accumulator = accumulatorMap.computeIfAbsent(line.ingredientId(),
                        id -> new Accumulator(line));
                accumulator.quantity = accumulator.quantity.add(lineQty);
            }
        }

        List<MergedIngredient> result = new ArrayList<>();
        for (Accumulator accumulator : accumulatorMap.values()) {
            BigDecimal rounded = UnitType.round(accumulator.quantity, accumulator.unit);
            if (rounded.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            result.add(new MergedIngredient(
                    accumulator.ingredientId,
                    accumulator.name,
                    accumulator.category,
                    accumulator.unit,
                    accumulator.pantry,
                    rounded));
        }
        return result;
    }

    private static final class Accumulator {
        private final Long ingredientId;
        private final String name;
        private final String category;
        private final String unit;
        private final boolean pantry;
        private BigDecimal quantity = BigDecimal.ZERO;

        private Accumulator(FormulaLine line) {
            this.ingredientId = line.ingredientId();
            this.name = line.name();
            this.category = line.category();
            this.unit = line.unit();
            this.pantry = line.pantry();
        }
    }
}
