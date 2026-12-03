package com.dinnerplan.shopping.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;



/**
 * 采购清单项实体，对应表 {@code shopping_list_item}。
 *
 * <p>按标准食材合并后的采购需求，{@code (list_id, ingredient_id)} 唯一。
 * status 为 PENDING / PURCHASED / SKIPPED；SKIPPED 时必须带 skip_reason
 * （PANTRY 常备 / OWNED 家里已有）。pantry 保留生成时的常备标记作为快照；
 * 重新生成清单时只更新数量、单位与常备标记，不覆盖用户已设置的购买状态。</p>
 */
@Data
@TableName("shopping_list_item")
public class ShoppingListItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long listId;
    private Long ingredientId;
    private BigDecimal requiredQty;
    private String unit;
    private String status;
    private String skipReason;

    @TableField("is_pantry")
    private Boolean pantry;

    private String note;
    private LocalDateTime purchasedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
