package com.dinnerplan.wallet.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 拒绝每日劳动确认或拒绝卡券时使用。
 *
 * <p>拒绝原因是可选字段，主要用于给对方一个说明；后端仍应强制校验
 * 操作人是否为空间内另一名成员，以及记录是否处于可拒绝状态。</p>
 */
@Data
public class CouponRejectRequest {

    /** 可选的拒绝原因，最多 200 字。 */
    @Size(max = 200, message = "拒绝原因不能超过 200 字")
    private String reason;
}
