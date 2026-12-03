package com.dinnerplan.user.controller;

import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.user.service.UserService;
import com.dinnerplan.user.vo.UserMeVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;



@RestController
@RequestMapping("/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ApiResponse<com.dinnerplan.user.vo.UserMeVO> me() {
        return ApiResponse.ok(userService.me(com.dinnerplan.auth.UserContext.requireUserId()));
    }
}
