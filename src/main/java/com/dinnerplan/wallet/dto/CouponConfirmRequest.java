package com.dinnerplan.wallet.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 卡券完成确认请求。
 *
 * <p>只有卡券拥有者、在 completionDueAt 之后可以提交；completed=true 表示执行人已完成，
 * false 表示未完成，后端按 20%/40% 规则写入积分流水。</p>
 */
@Data
public class CouponConfirmRequest {

    /** true=已完成；false=未完成。不能为空，避免误判结算方向。 */
    @NotNull(message = "completed 不能为空")
    private Boolean completed;
}
