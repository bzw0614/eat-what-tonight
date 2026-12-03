package com.dinnerplan.shopping.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.shopping.model.ShoppingListItem;
import org.apache.ibatis.annotations.Mapper;



@Mapper
public interface ShoppingListItemMapper extends BaseMapper<ShoppingListItem> {
}
