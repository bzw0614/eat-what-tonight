package com.dinnerplan.recipe.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.recipe.model.Recipe;
import com.dinnerplan.recipe.vo.RecipeCardVO;
import com.dinnerplan.recipe.vo.RecipeDetailVO;
import com.dinnerplan.recipe.vo.RecipeIngredientVO;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;



@Mapper
public interface RecipeMapper extends BaseMapper<Recipe> {

    List<RecipeCardVO> selectCards(@Param("spaceId") Long spaceId,
                                   @Param("categoryId") Long categoryId,
                                   @Param("keyword") String keyword,
                                   @Param("offset") int offset,
                                   @Param("size") int size);

    long countCards(@Param("spaceId") Long spaceId,
                    @Param("categoryId") Long categoryId,
                    @Param("keyword") String keyword);

    RecipeDetailVO selectDetail(@Param("id") Long id, @Param("spaceId") Long spaceId);

    List<RecipeIngredientVO> selectIngredients(@Param("recipeId") Long recipeId);

    List<RecipeCardVO> selectRecommendCards(@Param("spaceId") Long spaceId,
                                            @Param("excludedIds") List<Long> excludedIds,
                                            @Param("limit") int limit);

    List<Long> selectRecentRecipeIds(@Param("spaceId") Long spaceId,
                                     @Param("recentDays") int recentDays);
}
