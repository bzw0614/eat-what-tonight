package com.dinnerplan.wallet.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.wallet.dto.CouponRejectRequest;
import com.dinnerplan.wallet.service.WalletStubService;
import com.dinnerplan.wallet.vo.DailyActionTodayVO;
import com.dinnerplan.wallet.vo.DailyActionVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/daily-actions")
@RequiredArgsConstructor
public class DailyActionController {

    private final WalletStubService walletService;

    /**
     * 查询当天做饭/刷碗记录，以及等待当前用户确认的对方劳动。
     */
    @GetMapping("/today")
    public ApiResponse<DailyActionTodayVO> today() {
        return ApiResponse.ok(walletService.today(UserContext.requireUserId()));
    }

    /**
     * 认领当天的做饭或刷碗，生成待确认记录；积分要等对方确认后才入账。
     */
    @PostMapping("/{actionType}/claim")
    public ApiResponse<DailyActionVO> claim(@PathVariable String actionType) {
        return ApiResponse.ok(walletService.claim(
                UserContext.requireUserId(), actionType));
    }

    /**
     * 确认对方的劳动，计算连续奖励并把积分写入账本。
     */
    @PostMapping("/{id}/confirm")
    public ApiResponse<DailyActionVO> confirm(@PathVariable Long id) {
        return ApiResponse.ok(walletService.confirm(UserContext.requireUserId(), id));
    }

    /**
     * 拒绝对方的劳动记录；本次不加分，连续天数中断。
     */
    @PostMapping("/{id}/reject")
    public ApiResponse<DailyActionVO> reject(@PathVariable Long id,
                                             @Valid @RequestBody(required = false)
                                             CouponRejectRequest request) {
        String reason = request == null ? null : request.getReason();
        return ApiResponse.ok(walletService.reject(
                UserContext.requireUserId(), id, reason));
    }
}
