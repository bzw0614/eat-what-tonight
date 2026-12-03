package com.dinnerplan.shopping.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;



@Data
public class ShoppingItemVO {

    private Long id;
    private Long ingredientId;
    private String name;
    private String category;
    private BigDecimal requiredQty;
    private String unit;
    private String status;
    private String skipReason;
    private Boolean pantry;
    private String note;
    private LocalDateTime purchasedAt;
}
