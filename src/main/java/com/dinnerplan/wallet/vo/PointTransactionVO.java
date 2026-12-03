package com.dinnerplan.wallet.vo;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 积分流水展示对象，对应 {@code GET /v1/points/transactions}。
 *
 * <p>流水由后端积分账本生成，只追加不修改；amount 为带符号的积分变化值。</p>
 */
@Data
public class PointTransactionVO {

    /** 流水主键。 */
    private Long id;

    /**
     * 流水类型。
     *
     * <p>常见值：CHORE_BASE、CHORE_STREAK_BONUS、COUPON_REDEEM、COUPON_REFUND、
     * COUPON_REWARD、COUPON_PENALTY、COUPON_COMPENSATION、ADJUST。</p>
     */
    private String entryType;

    /** 本次积分变化，正数为收入，负数为支出或扣减。 */
    private Integer amount;

    /** 本次变化完成后的账户余额，用于明细核对。 */
    private Integer balanceAfter;

    /** 展示给用户的流水备注，例如“今晚刷碗”或“兑换洗碗券”。 */
    private String remark;

    /** 流水创建时间。 */
    private LocalDateTime createdAt;
}
