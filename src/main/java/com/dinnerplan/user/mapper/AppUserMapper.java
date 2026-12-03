package com.dinnerplan.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.user.model.AppUser;
import org.apache.ibatis.annotations.Mapper;



@Mapper
public interface AppUserMapper extends BaseMapper<AppUser> {
}
