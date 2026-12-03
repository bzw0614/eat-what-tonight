package com.dinnerplan.recipe.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 菜谱实体，对应表 {@code recipe}。
 *
 * <p>所有菜谱都属于某个空间，仅本空间可见。status=DISABLED 后不再出现在列表和推荐中，
 * 但不影响已确认计划继续生成清单。base_servings 是配方的基准人数，用于按计划人数缩放数量。</p>
 */
@Data
@TableName("recipe")
public class Recipe {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spaceId;
    private Long categoryId;
    private String name;
    private String imageUrl;
    private Integer cookMinutes;
    private Integer baseServings;
    private String description;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
