package com.dinnerplan.shopping.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 采购清单实体，对应表 {@code shopping_list}。
 *
 * <p>由某份已确认（CONFIRMED）晚餐计划派生，一个计划最多一份清单（plan_id 唯一）。
 * plan_version 记录生成时计划的 version，用于判断 stale；status：ACTIVE 表示采购中，
 * DONE 表示已买齐或计划已完成归档。</p>
 */
@Data
@TableName("shopping_list")
public class ShoppingList {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long spaceId;
    private Long planId;
    private String status;
    private Integer planVersion;
    private LocalDateTime generatedAt;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
