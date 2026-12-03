package com.dinnerplan.shopping.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.shopping.domain.PlanIngredientRow;
import com.dinnerplan.shopping.model.ShoppingList;
import com.dinnerplan.shopping.model.ShoppingListItem;
import com.dinnerplan.shopping.vo.ShoppingItemVO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;



@Mapper
public interface ShoppingMapper extends BaseMapper<ShoppingList> {

    void upsertList(@Param("spaceId") Long spaceId,
                    @Param("planId") Long planId,
                    @Param("planVersion") Integer planVersion);

    List<PlanIngredientRow> selectIngredientRows(@Param("planId") Long planId);

    void upsertItems(@Param("listId") Long listId,
                     @Param("items") List<ShoppingListItem> items);

    void deleteMissingIngredients(@Param("listId") Long listId,
                                  @Param("ingredientIds") List<Long> ingredientIds);

    List<ShoppingItemVO> selectItemVOs(@Param("listId") Long listId);
}
