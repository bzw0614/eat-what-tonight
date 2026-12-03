package com.dinnerplan.shopping.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;



@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShoppingItemUpdateVO {

    private ShoppingItemVO item;
    private ShoppingSummaryVO summary;
}
