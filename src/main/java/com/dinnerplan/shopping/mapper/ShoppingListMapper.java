package com.dinnerplan.shopping.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.shopping.model.ShoppingList;
import org.apache.ibatis.annotations.Mapper;



@Mapper
public interface ShoppingListMapper extends BaseMapper<ShoppingList> {
}
