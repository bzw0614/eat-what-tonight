package com.dinnerplan.shopping.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;



@Data
public class ShoppingListVO {

    private Long id;
    private Long planId;
    private LocalDate planDate;
    private String status;
    private Boolean stale;
    private Boolean editable;
    private Integer planVersion;
    private LocalDateTime generatedAt;
    private LocalDateTime completedAt;
    private ShoppingSummaryVO summary;
    private List<ShoppingItemVO> items;
}
