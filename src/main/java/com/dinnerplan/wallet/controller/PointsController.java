package com.dinnerplan.wallet.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.common.api.PageResult;
import com.dinnerplan.wallet.service.WalletStubService;
import com.dinnerplan.wallet.vo.PointTransactionVO;
import com.dinnerplan.wallet.vo.PointsAccountVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/points")
@RequiredArgsConstructor
public class PointsController {

    private final WalletStubService walletService;

    /**
     * 查询当前用户的积分账户：可用余额、累计获得/消耗、待确认积分和连续天数。
     */
    @GetMapping("/account")
    public ApiResponse<PointsAccountVO> account() {
        return ApiResponse.ok(walletService.account(UserContext.requireUserId()));
    }

    /**
     * 分页查询当前用户的积分明细。
     */
    @GetMapping("/transactions")
    public ApiResponse<PageResult<PointTransactionVO>> transactions(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(walletService.transactions(
                UserContext.requireUserId(), page, size));
    }
}
