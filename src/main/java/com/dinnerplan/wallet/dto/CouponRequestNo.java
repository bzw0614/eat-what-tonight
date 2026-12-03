package com.dinnerplan.wallet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 卡券兑换或使用请求。
 *
 * <p>requestNo 由前端生成，用于幂等：网络重试时后端应返回第一次创建的卡券，
 * 不能重复扣积分或重复创建卡券。</p>
 */
@Data
public class CouponRequestNo {

    /** 客户端幂等号，同一空间内唯一；建议 UUID 或“时间戳 + 随机串”。 */
    @NotBlank(message = "requestNo 不能为空")
    @Size(max = 64, message = "requestNo 过长")
    private String requestNo;
}
