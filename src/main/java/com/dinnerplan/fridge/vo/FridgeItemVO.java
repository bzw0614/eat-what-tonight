package com.dinnerplan.fridge.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class FridgeItemVO {

    private Long id;
    private Long ingredientId;
    private String name;
    private String category;
    private String zone;
    private String unit;
    private BigDecimal quantity;
    private LocalDate expiryDate;
    private Long daysLeft;
    /**
     * FRESH / EXPIRING / EXPIRED / UNKNOWN
     */
    private String status;
}
