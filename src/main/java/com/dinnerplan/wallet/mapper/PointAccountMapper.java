package com.dinnerplan.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.wallet.model.PointAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 积分账户 Mapper。
 *
 * <p>继承 BaseMapper 后自动拥有 selectById、selectOne、selectList、
 * insert、updateById、deleteById 等单表方法，不需要手写 XML。</p>
 */
@Mapper
public interface PointAccountMapper extends BaseMapper<PointAccount> {

    /**
     * 条件扣减积分，余额不足时返回 0，避免并发超扣。
     */
    @Update("""
            UPDATE point_account
            SET balance = balance - #{points},
                total_spent = total_spent + #{points}
            WHERE user_id = #{userId}
              AND space_id = #{spaceId}
              AND balance >= #{points}
            """)
    int deduct(@Param("userId") Long userId,
               @Param("spaceId") Long spaceId,
               @Param("points") Integer points);

    /**
     * 退还积分，同时把累计消耗减回去。
     */
    @Update("""
            UPDATE point_account
            SET balance = balance + #{points},
                total_spent = GREATEST(0, total_spent - #{points})
            WHERE user_id = #{userId}
              AND space_id = #{spaceId}
            """)
    int refund(@Param("userId") Long userId,
               @Param("spaceId") Long spaceId,
               @Param("points") Integer points);

    /**
     * 增加可用余额和累计获得积分。
     */
    @Update("""
            UPDATE point_account
            SET balance = balance + #{points},
                total_earned = total_earned + #{points}
            WHERE user_id = #{userId}
              AND space_id = #{spaceId}
            """)
    int addEarned(@Param("userId") Long userId,
                  @Param("spaceId") Long spaceId,
                  @Param("points") Integer points);

    /**
     * 扣减未完成卡券的惩罚积分，并增加累计消耗。
     */
    @Update("""
            UPDATE point_account
            SET balance = balance - #{points},
                total_spent = total_spent + #{points}
            WHERE user_id = #{userId}
              AND space_id = #{spaceId}
              AND balance >= #{points}
            """)
    int deductPenalty(@Param("userId") Long userId,
                      @Param("spaceId") Long spaceId,
                      @Param("points") Integer points);
}
