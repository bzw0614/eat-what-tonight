package com.dinnerplan.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.wallet.model.PointTransaction;
import org.apache.ibatis.annotations.Mapper;

/**
 * 积分流水 Mapper。
 */
@Mapper
public interface PointTransactionMapper extends BaseMapper<PointTransaction> {
}
