package com.dinnerplan.space.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.space.model.CoupleSpace;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;



@Mapper
public interface CoupleSpaceMapper extends BaseMapper<CoupleSpace> {

    /**
     * 原子占位：仅当未满员时成员数 +1，返回 0 表示已满。
     */
    @Update("UPDATE couple_space SET member_count = member_count + 1 "
            + "WHERE id = #{spaceId} AND member_count < #{maxMembers}")
    int incrementMemberCountIfNotFull(@Param("spaceId") Long spaceId,
                                      @Param("maxMembers") int maxMembers);
}
