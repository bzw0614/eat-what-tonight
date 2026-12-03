package com.dinnerplan.recipe.dto;

import com.dinnerplan.common.constant.Limits;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;



/**
 * 新增/编辑自建菜谱的请求。spaceId 由服务端从登录态推导，不接受客户端传入。
 */
@Data
public class SaveRecipeRequest {

    @NotBlank(message = "菜名不能为空")
    @Size(max = Limits.MAX_RECIPE_NAME_LENGTH, message = "菜名不能超过 64 个字")
    private String name;

    @NotBlank(message = "分类不能为空")
    private String category;

    @NotNull(message = "烹饪时长不能为空")
    @Min(value = Limits.MIN_COOK_MINUTES, message = "烹饪时长必须在 1-240 分钟之间")
    @Max(value = Limits.MAX_COOK_MINUTES, message = "烹饪时长必须在 1-240 分钟之间")
    private Integer cookMinutes;

    @NotNull(message = "基准人数不能为空")
    @Min(value = Limits.MIN_SERVINGS, message = "基准人数必须在 1-4 之间")
    @Max(value = Limits.MAX_SERVINGS, message = "基准人数必须在 1-4 之间")
    private Integer baseServings;

    @Size(max = Limits.MAX_RECIPE_DESCRIPTION_LENGTH, message = "简介不能超过 500 个字")
    private String description;

    @Size(max = Limits.MAX_RECIPE_IMAGE_URL_LENGTH, message = "图片地址过长")
    private String imageUrl;

    @Valid
    @NotEmpty(message = "至少添加一种食材")
    @Size(min = Limits.MIN_RECIPE_INGREDIENTS, max = Limits.MAX_RECIPE_INGREDIENTS,
            message = "食材数量必须在 1-20 之间")
    private List<RecipeIngredientRequest> ingredients;

    /**
     * 烹饪步骤。新建时可为空；编辑时为 null 表示保留原步骤，传空数组表示清空。
     */
    @Valid
    @Size(max = Limits.MAX_RECIPE_STEPS, message = "步骤不能超过 20 步")
    private List<RecipeStepRequest> steps;
}
