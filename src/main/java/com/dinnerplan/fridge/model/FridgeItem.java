package com.dinnerplan.fridge.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("fridge_item")
public class FridgeItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spaceId;
    private Long ingredientId;
    private String zone;
    private BigDecimal quantity;
    private LocalDate expiryDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
