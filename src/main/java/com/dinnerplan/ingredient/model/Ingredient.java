package com.dinnerplan.ingredient.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 标准食材实体，对应表 {@code ingredient}。
 *
 * <p>全局共享的食材字典，按名称唯一；每种食材固定一个单位（克、毫升、个等），
 * 从根上避免单位换算。is_pantry=1 表示常备调料，生成清单时默认标记为不买。
 * 菜谱配方和采购清单项都引用该表的主键。</p>
 */
@Data
@TableName("ingredient")
public class Ingredient {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spaceId;
    private String name;
    private String category;
    private String unit;

    @TableField("is_pantry")
    private Boolean pantry;

    private String status;
    private Integer sort;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
