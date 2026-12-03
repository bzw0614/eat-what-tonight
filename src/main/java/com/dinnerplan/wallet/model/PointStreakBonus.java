package com.dinnerplan.wallet.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 连续天数里程碑奖励，对应表 {@code point_streak_bonus}。
 *
 * <p>达到某个连续天数当天额外奖励一次，例如连续 3 天 20 分、7 天 30 分。</p>
 */
@Data
@TableName("point_streak_bonus")
public class PointStreakBonus {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String actionType;
    private Integer streakDay;
    private Integer bonusPoints;
}
