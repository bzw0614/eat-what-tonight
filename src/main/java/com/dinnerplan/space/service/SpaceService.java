package com.dinnerplan.space.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dinnerplan.common.constant.Limits;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.common.util.InviteCodeGenerator;
import com.dinnerplan.common.cache.CacheKeys;
import com.dinnerplan.common.cache.CacheService;
import com.dinnerplan.ingredient.service.IngredientDefaults;
import com.dinnerplan.space.mapper.CoupleSpaceMapper;
import com.dinnerplan.space.mapper.CoupleSpaceMemberMapper;
import com.dinnerplan.space.model.CoupleSpace;
import com.dinnerplan.space.model.CoupleSpaceMember;
import com.dinnerplan.space.vo.SpaceMemberVO;
import com.dinnerplan.space.vo.SpaceVO;
import com.dinnerplan.user.mapper.AppUserMapper;
import com.dinnerplan.user.model.AppUser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;



@Service
@RequiredArgsConstructor
public class SpaceService {

    private final CoupleSpaceMapper spaceMapper;
    private final CoupleSpaceMemberMapper memberMapper;
    private final AppUserMapper userMapper;
    private final IngredientDefaults ingredientDefaults;
    private final CacheService cacheService;
    private final SpacePurgeService spacePurgeService;

    @Value("${app.redis.member-ttl-minutes:10}")
    private long memberTtlMinutes;

    @Transactional(rollbackFor = Exception.class)
    public SpaceVO createSpace(Long userId, String name) {
        ensureNoSpace(userId);
        String spaceName = (name == null || name.isBlank()) ? "我们的小家" : name.trim();
        if (spaceName.length() > 20) {
            throw new BizException(ErrorCode.INVALID_PARAM, "空间名长度不能超过 20");
        }

        CoupleSpace space = new CoupleSpace();
        space.setName(spaceName);
        space.setMemberCount(0);
        insertWithUniqueInviteCode(space);

        CoupleSpaceMember member = new CoupleSpaceMember();
        member.setSpaceId(space.getId());
        member.setUserId(userId);
        member.setMemberRole("CREATOR");
        try {
            memberMapper.insert(member);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.ALREADY_IN_SPACE, "已加入空间");
        }
        spaceMapper.update(null, new LambdaUpdateWrapper<CoupleSpace>()
                .eq(CoupleSpace::getId, space.getId())
                .set(CoupleSpace::getMemberCount, 1));
        ingredientDefaults.seed(space.getId());
        cacheService.deleteAfterCommit(CacheKeys.memberSpace(userId));
        space.setMemberCount(1);
        return toVO(space, userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public SpaceVO joinSpace(Long userId, String rawInviteCode) {
        ensureNoSpace(userId);
        String inviteCode = InviteCodeGenerator.normalize(rawInviteCode);
        if (!InviteCodeGenerator.isValidFormat(inviteCode)) {
            throw new BizException(ErrorCode.INVALID_INVITE_CODE);
        }
        CoupleSpace space = spaceMapper.selectOne(
                new LambdaQueryWrapper<CoupleSpace>().eq(CoupleSpace::getInviteCode, inviteCode));
        if (space == null) {
            throw new BizException(ErrorCode.INVALID_INVITE_CODE);
        }
        if (space.getMemberCount() != null && space.getMemberCount() >= Limits.MAX_SPACE_MEMBERS) {
            throw spaceFull();
        }
        int updated = spaceMapper.incrementMemberCountIfNotFull(space.getId(), Limits.MAX_SPACE_MEMBERS);
        if (updated == 0) {
            throw spaceFull();
        }
        CoupleSpaceMember member = new CoupleSpaceMember();
        member.setSpaceId(space.getId());
        member.setUserId(userId);
        member.setMemberRole("MEMBER");
        try {
            memberMapper.insert(member);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.ALREADY_IN_SPACE, "已加入空间");
        }
        cacheService.deleteAfterCommit(CacheKeys.memberSpace(userId));
        return toVO(spaceMapper.selectById(space.getId()), userId);
    }

    /**
     * 退出当前空间。
     *
     * <p>还有另一名成员时只删除自己的成员关系：创建者退出会把对方提升为创建者；
     * 最后一名成员退出时，空间与空间内数据一起删除（不可恢复）。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void leaveSpace(Long userId) {
        CoupleSpaceMember membership = requireMembership(userId);
        CoupleSpace space = lockSpace(membership.getSpaceId());
        memberMapper.deleteById(membership.getId());

        if (space == null) {
            // 空间已被删除的脏数据，清掉成员关系即可
            cacheService.deleteAfterCommit(CacheKeys.memberSpace(userId));
            return;
        }

        int remaining = Math.max(0, memberCountOf(space) - 1);
        if (remaining == 0) {
            // 最后一人退出：按依赖顺序清理空间数据，再删除空间行
            spacePurgeService.purge(space.getId());
            spaceMapper.deleteById(space.getId());
            cacheService.deleteAfterCommit(CacheKeys.memberSpace(userId));
            return;
        }

        if ("CREATOR".equals(membership.getMemberRole())) {
            CoupleSpaceMember other = memberMapper.selectOne(
                    new LambdaQueryWrapper<CoupleSpaceMember>()
                            .eq(CoupleSpaceMember::getSpaceId, space.getId()));
            if (other != null) {
                memberMapper.update(null, new LambdaUpdateWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getId, other.getId())
                        .set(CoupleSpaceMember::getMemberRole, "CREATOR"));
            }
        }
        spaceMapper.update(null, new LambdaUpdateWrapper<CoupleSpace>()
                .eq(CoupleSpace::getId, space.getId())
                .set(CoupleSpace::getMemberCount, remaining));
        cacheService.deleteAfterCommit(CacheKeys.memberSpace(userId));
    }

    /**
     * 创建者把另一名成员移出空间。
     *
     * <p>移除后对方立即失去访问权限，邀请码会重新生成，避免对方用旧码再次加入。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public SpaceVO removeMember(Long userId, Long targetUserId) {
        CoupleSpaceMember me = requireMembership(userId);
        if (!"CREATOR".equals(me.getMemberRole())) {
            throw new BizException(ErrorCode.INVALID_STATE, "只有创建者可以移除成员");
        }
        if (Objects.equals(userId, targetUserId)) {
            throw new BizException(ErrorCode.INVALID_STATE, "不能移除自己，请使用退出空间");
        }

        CoupleSpace space = lockSpace(me.getSpaceId());
        if (space == null) {
            throw new BizException(ErrorCode.NO_SPACE);
        }
        CoupleSpaceMember target = memberMapper.selectOne(
                new LambdaQueryWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getSpaceId, space.getId())
                        .eq(CoupleSpaceMember::getUserId, targetUserId));
        if (target == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if ("CREATOR".equals(target.getMemberRole())) {
            throw new BizException(ErrorCode.INVALID_STATE, "不能移除创建者");
        }

        memberMapper.deleteById(target.getId());
        int remaining = Math.max(1, memberCountOf(space) - 1);
        rotateInviteCode(space.getId(), remaining);
        cacheService.deleteAfterCommit(CacheKeys.memberSpace(targetUserId));
        return currentSpace(userId);
    }

    public SpaceVO currentSpace(Long userId) {
        CoupleSpaceMember membership = requireMembership(userId);
        CoupleSpace space = spaceMapper.selectById(membership.getSpaceId());
        if (space == null) {
            throw new BizException(ErrorCode.NO_SPACE);
        }
        return toVO(space, userId);
    }

    public CoupleSpaceMember requireMembership(Long userId) {
        CoupleSpaceMember member = memberMapper.selectOne(
                new LambdaQueryWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getUserId, userId));
        if (member == null) {
            throw new BizException(ErrorCode.NO_SPACE);
        }
        return member;
    }

    /**
     * 取当前登录用户的 spaceId。
     *
     * <p>先查 Redis，没有再查 couple_space_member；用户没加入空间时抛 40403。
     * 业务查询要用返回的 spaceId 过滤，不能使用前端传的 spaceId。</p>
     *
     * <p>交接备注：这里只确认“用户属于哪个空间”，不校验具体资源权限。
     * 以后支持多空间或退出空间时，要同步调整这里和缓存清理。</p>
     */
    public Long requireSpaceId(Long userId) {
        // 先看缓存，命中就直接返回
        Long cached = cacheService.get(CacheKeys.memberSpace(userId), Long.class);
        if (cached != null) {
            return cached;
        }
        // 缓存没有再查成员表；没加入空间时 requireMembership 会抛 40403
        Long spaceId = requireMembership(userId).getSpaceId();
        // 写入缓存，默认 10 分钟；创建/加入空间时会清掉
        cacheService.set(CacheKeys.memberSpace(userId), spaceId,
                Duration.ofMinutes(Math.max(1, memberTtlMinutes)));
        return spaceId;
    }

    public CoupleSpace requireSpace(Long userId) {
        CoupleSpaceMember membership = requireMembership(userId);
        CoupleSpace space = spaceMapper.selectById(membership.getSpaceId());
        if (space == null) {
            throw new BizException(ErrorCode.NO_SPACE);
        }
        return space;
    }

    private void ensureNoSpace(Long userId) {
        Long count = memberMapper.selectCount(
                new LambdaQueryWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getUserId, userId));
        if (count != null && count > 0) {
            CoupleSpaceMember member = memberMapper.selectOne(
                    new LambdaQueryWrapper<CoupleSpaceMember>()
                            .eq(CoupleSpaceMember::getUserId, userId));
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("spaceId", member.getSpaceId());
            throw new BizException(ErrorCode.ALREADY_IN_SPACE, "已加入空间", data);
        }
    }

    private void insertWithUniqueInviteCode(CoupleSpace space) {
        for (int attempt = 0; attempt < 10; attempt++) {
            space.setInviteCode(InviteCodeGenerator.generate());
            try {
                spaceMapper.insert(space);
                return;
            } catch (DuplicateKeyException ex) {
                // 邀请码碰撞，重新生成
            }
        }
        throw new BizException(ErrorCode.INTERNAL, "邀请码生成失败，请重试");
    }

    private BizException spaceFull() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("maxMembers", Limits.MAX_SPACE_MEMBERS);
        return new BizException(ErrorCode.SPACE_FULL, "空间已满", data);
    }

    /**
     * 锁定空间行，避免两人同时退出 / 移除时成员数计算错乱。
     */
    private CoupleSpace lockSpace(Long spaceId) {
        return spaceMapper.selectOne(new LambdaQueryWrapper<CoupleSpace>()
                .eq(CoupleSpace::getId, spaceId)
                .last("FOR UPDATE"));
    }

    private int memberCountOf(CoupleSpace space) {
        if (space.getMemberCount() != null) {
            return space.getMemberCount();
        }
        Long count = memberMapper.selectCount(new LambdaQueryWrapper<CoupleSpaceMember>()
                .eq(CoupleSpaceMember::getSpaceId, space.getId()));
        return count == null ? 0 : count.intValue();
    }

    /**
     * 移除成员后轮换邀请码，避免被移除的人用旧码重新加入。
     */
    private void rotateInviteCode(Long spaceId, int remaining) {
        for (int attempt = 0; attempt < 10; attempt++) {
            String code = InviteCodeGenerator.generate();
            try {
                int rows = spaceMapper.update(null, new LambdaUpdateWrapper<CoupleSpace>()
                        .eq(CoupleSpace::getId, spaceId)
                        .set(CoupleSpace::getInviteCode, code)
                        .set(CoupleSpace::getMemberCount, remaining));
                if (rows > 0) {
                    return;
                }
            } catch (DuplicateKeyException ex) {
                // 邀请码碰撞，重新生成
            }
        }
        throw new BizException(ErrorCode.INTERNAL, "邀请码生成失败，请重试");
    }

    private SpaceVO toVO(CoupleSpace space, Long currentUserId) {
        SpaceVO vo = new SpaceVO();
        vo.setId(space.getId());
        vo.setName(space.getName());
        vo.setInviteCode(space.getInviteCode());
        vo.setMemberCount(space.getMemberCount());
        vo.setMaxMembers(Limits.MAX_SPACE_MEMBERS);
        vo.setCreatedAt(space.getCreatedAt());

        List<CoupleSpaceMember> members = memberMapper.selectList(
                new LambdaQueryWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getSpaceId, space.getId())
                        .orderByAsc(CoupleSpaceMember::getId));
        List<SpaceMemberVO> memberVOs = new ArrayList<>();
        for (CoupleSpaceMember member : members) {
            AppUser user = userMapper.selectById(member.getUserId());
            SpaceMemberVO memberVO = new SpaceMemberVO();
            memberVO.setUserId(member.getUserId());
            memberVO.setNickname(user == null ? null : user.getNickname());
            memberVO.setAvatarUrl(user == null ? null : user.getAvatarUrl());
            memberVO.setMemberRole(member.getMemberRole());
            memberVO.setJoinedAt(member.getJoinedAt());
            memberVOs.add(memberVO);
            if (member.getUserId().equals(currentUserId)) {
                vo.setMyRole(member.getMemberRole());
            }
        }
        vo.setMembers(memberVOs);
        vo.setMemberCount(space.getMemberCount() == null ? memberVOs.size() : space.getMemberCount());
        return vo;
    }
}
