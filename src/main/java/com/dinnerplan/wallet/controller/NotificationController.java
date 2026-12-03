package com.dinnerplan.wallet.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.common.api.PageResult;
import com.dinnerplan.wallet.dto.NotificationSubscribeRequest;
import com.dinnerplan.wallet.service.WalletStubService;
import com.dinnerplan.wallet.vo.NotificationVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final WalletStubService walletService;

    /**
     * 分页查询当前用户的站内通知。
     */
    @GetMapping
    public ApiResponse<PageResult<NotificationVO>> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(walletService.notifications(
                UserContext.requireUserId(), page, size));
    }

    /**
     * 保存用户同意的微信订阅消息模板，用于后续发送提醒。
     */
    @PostMapping("/subscriptions")
    public ApiResponse<Void> subscribe(@Valid @RequestBody NotificationSubscribeRequest request) {
        walletService.subscribe(UserContext.requireUserId(), request.getTemplateIds());
        return ApiResponse.ok();
    }

    /**
     * 把一条站内通知标记为已读。
     */
    @PostMapping("/{id}/read")
    public ApiResponse<Void> read(@PathVariable Long id) {
        walletService.readNotification(UserContext.requireUserId(), id);
        return ApiResponse.ok();
    }
}
