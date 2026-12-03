package com.dinnerplan.space.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 空间销毁前的数据清理。
 *
 * <p>直接删除 {@code couple_space} 会触发外键级联，但空间内的表之间存在 RESTRICT
 * 引用（如 {@code recipe_ingredient.ingredient_id}、{@code meal_plan_item.recipe_id}、
 * {@code point_transaction.space_id}），MySQL 的级联顺序无法保证，会报 1451。
 * 这里按依赖顺序显式删除，最后再由 {@code SpaceService} 删除空间行。</p>
 *
 * <p>只用于“最后一名成员退出”这种整空间销毁场景；成员退出/被移除不会调用。</p>
 */
@Service
@RequiredArgsConstructor
public class SpacePurgeService {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 删除空间下的业务数据（不含空间行本身）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void purge(Long spaceId) {
        // 清单项 → 清单（清单项引用食材，食材最后删）
        jdbcTemplate.update(
                "DELETE i FROM shopping_list_item i "
                        + "JOIN shopping_list l ON l.id = i.list_id WHERE l.space_id = ?", spaceId);
        jdbcTemplate.update("DELETE FROM shopping_list WHERE space_id = ?", spaceId);

        // 计划菜品 → 计划（计划菜品引用菜谱，菜谱稍后删）
        jdbcTemplate.update(
                "DELETE mpi FROM meal_plan_item mpi "
                        + "JOIN meal_plan m ON m.id = mpi.plan_id WHERE m.space_id = ?", spaceId);
        jdbcTemplate.update("DELETE FROM meal_plan WHERE space_id = ?", spaceId);

        // 步骤 / 配方 → 菜谱
        jdbcTemplate.update(
                "DELETE rs FROM recipe_step rs "
                        + "JOIN recipe r ON r.id = rs.recipe_id WHERE r.space_id = ?", spaceId);
        jdbcTemplate.update(
                "DELETE ri FROM recipe_ingredient ri "
                        + "JOIN recipe r ON r.id = ri.recipe_id WHERE r.space_id = ?", spaceId);
        jdbcTemplate.update("DELETE FROM recipe WHERE space_id = ?", spaceId);
        jdbcTemplate.update("DELETE FROM recipe_category WHERE space_id = ?", spaceId);

        // 冰箱引用食材，先删库存；积分流水对空间是 RESTRICT，先删流水
        jdbcTemplate.update("DELETE FROM fridge_item WHERE space_id = ?", spaceId);
        jdbcTemplate.update("DELETE FROM point_transaction WHERE space_id = ?", spaceId);

        // 最后删食材，此时配方、清单项、冰箱都已清空
        jdbcTemplate.update("DELETE FROM ingredient WHERE space_id = ?", spaceId);
    }
}
