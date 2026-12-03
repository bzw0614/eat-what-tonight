package com.dinnerplan.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dinnerplan.auth.WxApiClient;
import com.dinnerplan.auth.dto.LoginRequest;
import com.dinnerplan.auth.vo.LoginResponse;
import com.dinnerplan.space.mapper.CoupleSpaceMemberMapper;
import com.dinnerplan.space.model.CoupleSpaceMember;
import com.dinnerplan.user.mapper.AppUserMapper;
import com.dinnerplan.user.model.AppUser;
import com.dinnerplan.user.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;



@Service
@RequiredArgsConstructor
public class AuthService {

    private final WxApiClient wxApiClient;
    private final JwtService jwtService;
    private final AppUserMapper userMapper;
    private final CoupleSpaceMemberMapper memberMapper;

    public LoginResponse login(LoginRequest request) {
        // 外部接口不进事务
        String openid = wxApiClient.code2Session(request.getCode().trim());
        AppUser user = upsertUser(openid, request.getNickname(), request.getAvatarUrl());
        CoupleSpaceMember member = memberMapper.selectOne(
                new LambdaQueryWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getUserId, user.getId()));
        String token = jwtService.issue(user.getId());
        return new LoginResponse(token, "Bearer", jwtService.getExpireSeconds(),
                new UserVO(user.getId(), user.getNickname(), user.getAvatarUrl()),
                member == null ? null : member.getSpaceId());
    }

    private AppUser upsertUser(String openid, String nickname, String avatarUrl) {
        AppUser user = userMapper.selectOne(
                new LambdaQueryWrapper<AppUser>().eq(AppUser::getOpenid, openid));
        if (user == null) {
            AppUser created = new AppUser();
            created.setOpenid(openid);
            created.setNickname(blankToNull(nickname));
            created.setAvatarUrl(blankToNull(avatarUrl));
            try {
                userMapper.insert(created);
                return created;
            } catch (DuplicateKeyException ex) {
                // 并发首次登录：另一线程已创建，回读即可
                return userMapper.selectOne(
                        new LambdaQueryWrapper<AppUser>().eq(AppUser::getOpenid, openid));
            }
        }
        LambdaUpdateWrapper<AppUser> update = new LambdaUpdateWrapper<AppUser>()
                .eq(AppUser::getId, user.getId());
        boolean changed = false;
        if (nickname != null && !nickname.isBlank()) {
            update.set(AppUser::getNickname, nickname.trim());
            user.setNickname(nickname.trim());
            changed = true;
        }
        if (avatarUrl != null && !avatarUrl.isBlank()) {
            update.set(AppUser::getAvatarUrl, avatarUrl.trim());
            user.setAvatarUrl(avatarUrl.trim());
            changed = true;
        }
        // 微信登录只传 code，nickname/avatar 都为空时不能生成空 UPDATE
        if (changed) {
            userMapper.update(null, update);
        }
        return user;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
