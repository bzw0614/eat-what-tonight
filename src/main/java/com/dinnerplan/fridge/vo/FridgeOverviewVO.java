package com.dinnerplan.fridge.vo;

import lombok.Data;

import java.util.List;

@Data
public class FridgeOverviewVO {

    private List<FridgeItemVO> items;
    private Integer total;
    private Integer expiringCount;
    private Integer expiredCount;
    private List<FridgeSuggestionVO> suggestions;
}
