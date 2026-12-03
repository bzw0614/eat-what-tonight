package com.dinnerplan.mealplan.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;



@Data
public class VersionRequest {

    @NotNull(message = "version 不能为空")
    @Min(value = 0, message = "version 不合法")
    private Integer version;

    /**
     * 确认菜单时是否同时生成采购清单。
     * 为空时保持旧行为：已有清单则重建，首次确认不生成。
     */
    private Boolean generateShoppingList;
}
