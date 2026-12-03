package com.dinnerplan.recipe.dto;

import com.dinnerplan.common.constant.Limits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 菜谱中的一个烹饪步骤。
 *
 * <p>步骤顺序由请求数组顺序决定，后端保存为 stepNo 1..N；
 * 编辑时整个数组替换旧步骤。</p>
 */
@Data
public class RecipeStepRequest {

    /** 步骤内容，不能为空，最多 500 字。 */
    @NotBlank(message = "步骤内容不能为空")
    @Size(max = Limits.MAX_RECIPE_STEP_LENGTH, message = "步骤内容不能超过 500 个字")
    private String content;
}
