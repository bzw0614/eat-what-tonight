package com.dinnerplan.shopping.vo;

import lombok.Data;



@Data
public class ShoppingSummaryVO {

    private Integer totalCount;
    private Integer pendingCount;
    private Integer purchasedCount;
    private Integer skippedCount;
    private Integer pantrySkippedCount;
    private Integer ownedSkippedCount;
}
