package com.dinnerplan.common.constant;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;



/**
 * 单位与取整规则（BR-03）：
 * 计数单位向上取整；计量单位（克/毫升）HALF_UP 保留 2 位。
 */
public final class UnitType {

    private static final Set<String> COUNT_UNITS =
            Set.of("个", "根", "颗", "把", "袋", "盒", "片", "块", "条");

    private UnitType() {
    }

    public static boolean isCountUnit(String unit) {
        return unit != null && COUNT_UNITS.contains(unit);
    }

    public static BigDecimal round(BigDecimal quantity, String unit) {
        if (quantity == null) {
            return BigDecimal.ZERO;
        }
        if (isCountUnit(unit)) {
            return quantity.setScale(0, RoundingMode.CEILING);
        }
        return quantity.setScale(2, RoundingMode.HALF_UP);
    }
}
