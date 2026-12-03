package com.dinnerplan.fridge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.fridge.model.FridgeItem;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface FridgeItemMapper extends BaseMapper<FridgeItem> {
}
