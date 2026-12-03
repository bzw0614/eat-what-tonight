package com.dinnerplan.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.space.mapper.CoupleSpaceMapper;
import com.dinnerplan.space.mapper.CoupleSpaceMemberMapper;
import com.dinnerplan.space.model.CoupleSpace;
import com.dinnerplan.space.model.CoupleSpaceMember;
import com.dinnerplan.user.mapper.AppUserMapper;
import com.dinnerplan.user.model.AppUser;
import com.dinnerplan.user.vo.UserMeVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;



@Service
@RequiredArgsConstructor
public class UserService {

    private final AppUserMapper userMapper;
    private final CoupleSpaceMemberMapper memberMapper;
    private final CoupleSpaceMapper spaceMapper;

    public UserMeVO me(Long userId) {
        AppUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        UserMeVO vo = new UserMeVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        CoupleSpaceMember member = memberMapper.selectOne(
                new LambdaQueryWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getUserId, userId));
        if (member != null) {
            CoupleSpace space = spaceMapper.selectById(member.getSpaceId());
            if (space != null) {
                vo.setSpaceId(space.getId());
                vo.setSpaceName(space.getName());
                vo.setMemberRole(member.getMemberRole());
            }
        }
        return vo;
    }
}
