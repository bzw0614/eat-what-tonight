package com.dinnerplan.recipe.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;



@Data
public class CreateRecipeCategoryRequest {

    @NotBlank(message = "分类名称不能为空")
    @Size(max = 16, message = "分类名称不能超过 16 个字")
    private String name;
}
