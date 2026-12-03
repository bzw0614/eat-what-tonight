package com.dinnerplan.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.wallet.model.PointStreakBonus;
import org.apache.ibatis.annotations.Mapper;

/**
 * 连续天数里程碑奖励 Mapper。
 */
@Mapper
public interface PointStreakBonusMapper extends BaseMapper<PointStreakBonus> {
}
