package com.dinnerplan.shopping.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;



@Data
public class UpdateShoppingItemRequest {

    @Size(max = 16, message = "status 不合法")
    private String status;

    @Size(max = 16, message = "skipReason 不合法")
    private String skipReason;

    @Size(max = 100, message = "备注不能超过 100 字")
    private String note;
}
