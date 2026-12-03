package com.dinnerplan.wallet.controller;

import com.dinnerplan.auth.UserContext;
import com.dinnerplan.common.api.ApiResponse;
import com.dinnerplan.wallet.dto.CouponConfirmRequest;
import com.dinnerplan.wallet.dto.CouponRejectRequest;
import com.dinnerplan.wallet.dto.CouponRequestNo;
import com.dinnerplan.wallet.service.WalletStubService;
import com.dinnerplan.wallet.vo.CouponTypeVO;
import com.dinnerplan.wallet.vo.UserCouponVO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final WalletStubService walletService;

    /**
     * 查询兑换商城上架的卡券类型和所需积分。
     */
    @GetMapping("/mall")
    public ApiResponse<List<CouponTypeVO>> mall() {
        return ApiResponse.ok(walletService.mall(UserContext.requireUserId()));
    }

    /**
     * 查询我的卡券：包括我持有的、对方指定我执行的，以及待处理状态。
     */
    @GetMapping("/mine")
    public ApiResponse<List<UserCouponVO>> mine(@RequestParam(required = false) String status) {
        return ApiResponse.ok(walletService.myCoupons(
                UserContext.requireUserId(), status));
    }

    /**
     * 用积分兑换一张卡券，成功后进入我的卡券。
     */
    @PostMapping("/{couponTypeId}/redeem")
    public ApiResponse<UserCouponVO> redeem(@PathVariable Long couponTypeId,
                                            @Valid @RequestBody CouponRequestNo request) {
        return ApiResponse.ok(walletService.redeem(
                UserContext.requireUserId(), couponTypeId, request.getRequestNo()));
    }

    /**
     * 使用一张未使用的卡券，通知空间内另一名成员接受。
     */
    @PostMapping("/{id}/use")
    public ApiResponse<UserCouponVO> use(@PathVariable Long id,
                                        @Valid @RequestBody CouponRequestNo request) {
        return ApiResponse.ok(walletService.use(
                UserContext.requireUserId(), id, request.getRequestNo()));
    }

    /**
     * 对方接受卡券；接受后三天提醒使用方确认是否完成。
     */
    @PostMapping("/{id}/accept")
    public ApiResponse<UserCouponVO> accept(@PathVariable Long id) {
        return ApiResponse.ok(walletService.accept(UserContext.requireUserId(), id));
    }

    /**
     * 对方拒绝卡券；卡券结束并退还使用方兑换积分。
     */
    @PostMapping("/{id}/reject")
    public ApiResponse<UserCouponVO> reject(@PathVariable Long id,
                                           @Valid @RequestBody(required = false)
                                           CouponRejectRequest request) {
        String reason = request == null ? null : request.getReason();
        return ApiResponse.ok(walletService.rejectCoupon(
                UserContext.requireUserId(), id, reason));
    }

    /**
     * 使用方确认卡券是否完成，并按完成/未完成结算双方积分。
     */
    @PostMapping("/{id}/confirm-completion")
    public ApiResponse<UserCouponVO> confirmCompletion(
            @PathVariable Long id,
            @Valid @RequestBody CouponConfirmRequest request) {
        return ApiResponse.ok(walletService.confirmCompletion(
                UserContext.requireUserId(), id, request.getCompleted()));
    }
}
