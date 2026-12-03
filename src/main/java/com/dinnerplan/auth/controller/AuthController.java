package com.dinnerplan.auth.controller;

import com.dinnerplan.auth.dto.LoginRequest;
import com.dinnerplan.auth.service.AuthService;
import com.dinnerplan.auth.vo.LoginResponse;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.common.ratelimit.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final RateLimiter rateLimiter;

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                            HttpServletRequest httpRequest) {
        rateLimiter.checkLogin(httpRequest);
        return ApiResponse.ok(authService.login(request));
    }
}
