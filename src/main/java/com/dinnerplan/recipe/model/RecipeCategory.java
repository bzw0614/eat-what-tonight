package com.dinnerplan.recipe.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 空间菜谱分类。分类名称就是 recipe.category 的取值，仅本空间可见。
 */
@Data
@TableName("recipe_category")
public class RecipeCategory {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spaceId;
    private String name;
    private Integer sort;
    private LocalDateTime createdAt;
}
