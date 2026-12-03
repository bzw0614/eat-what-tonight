package com.dinnerplan.mealplan.dto;

import com.dinnerplan.common.constant.Limits;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;



@Data
public class UpdateMealPlanRequest {

    @Min(value = Limits.MIN_SERVINGS, message = "用餐人数必须在 1-4 之间")
    @Max(value = Limits.MAX_SERVINGS, message = "用餐人数必须在 1-4 之间")
    private Integer servings;

    @Size(max = Limits.MAX_REMARK_LENGTH, message = "备注不能超过 200 字")
    private String remark;

    @Valid
    @NotEmpty(message = "至少选择 1 道菜")
    @Size(max = Limits.MAX_PLAN_ITEMS, message = "最多选择 8 道菜")
    private List<PlanItemRequest> items;

    @NotNull(message = "version 不能为空")
    @Min(value = 0, message = "version 不合法")
    private Integer version;
}
