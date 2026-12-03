package com.dinnerplan.fridge.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class FridgeItemCreateRequest {

    private Long ingredientId;

    @Size(max = 16, message = "食材名称不能超过 16 个字")
    private String ingredientName;

    private String category;

    private String zone;

    private String unit;

    private Boolean pantry;

    @NotNull(message = "请输入数量")
    @DecimalMin(value = "0.01", message = "数量必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "数量最多 2 位小数")
    private BigDecimal quantity;

    private LocalDate expiryDate;
}
