package com.dinnerplan.space.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.common.ratelimit.RateLimiter;
import com.dinnerplan.space.dto.CreateSpaceRequest;
import com.dinnerplan.space.dto.JoinSpaceRequest;
import com.dinnerplan.space.service.SpaceService;
import com.dinnerplan.space.vo.SpaceVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/spaces")
@RequiredArgsConstructor
public class SpaceController {

    private final SpaceService spaceService;
    private final RateLimiter rateLimiter;

    @PostMapping
    public ApiResponse<SpaceVO> create(@Valid @RequestBody CreateSpaceRequest request) {
        return ApiResponse.ok(spaceService.createSpace(UserContext.requireUserId(), request.getName()));
    }

    @GetMapping("/current")
    public ApiResponse<SpaceVO> current() {
        return ApiResponse.ok(spaceService.currentSpace(UserContext.requireUserId()));
    }

    @PostMapping("/join")
    public ApiResponse<SpaceVO> join(@Valid @RequestBody JoinSpaceRequest request,
                                     HttpServletRequest httpRequest) {
        Long userId = UserContext.requireUserId();
        rateLimiter.checkJoin(userId, httpRequest);
        return ApiResponse.ok(spaceService.joinSpace(userId, request.getInviteCode()));
    }

    /**
     * 退出当前空间；最后一名成员退出时，空间与空间内数据一起删除。
     */
    @PostMapping("/leave")
    public ApiResponse<Void> leave() {
        spaceService.leaveSpace(UserContext.requireUserId());
        return ApiResponse.ok();
    }

    /**
     * 创建者移除另一名成员；移除后对方立即失去访问权限，邀请码会更新。
     */
    @DeleteMapping("/members/{userId}")
    public ApiResponse<SpaceVO> removeMember(@PathVariable Long userId) {
        return ApiResponse.ok(spaceService.removeMember(
                UserContext.requireUserId(), userId));
    }
}
