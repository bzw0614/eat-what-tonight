package com.dinnerplan.wallet.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 做饭/刷碗基础积分规则，对应表 {@code point_rule}。
 */
@Data
@TableName("point_rule")
public class PointRule {

    @TableId(value = "action_type", type = IdType.INPUT)
    private String actionType;

    private Integer basePoints;
    private Integer longStreakAfterDays;
    private Integer longStreakExtraPoints;
}
