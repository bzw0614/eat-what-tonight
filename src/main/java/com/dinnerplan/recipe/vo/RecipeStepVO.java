package com.dinnerplan.recipe.vo;

import lombok.Data;

/**
 * 菜谱烹饪步骤展示对象，按 stepNo 升序返回。
 */
@Data
public class RecipeStepVO {

    /** 步骤主键。 */
    private Long id;

    /** 步骤序号，从 1 开始，与菜谱详情展示顺序一致。 */
    private Integer stepNo;

    /** 步骤内容。 */
    private String content;
}
