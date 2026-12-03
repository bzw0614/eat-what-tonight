package com.dinnerplan.wallet.vo;

import lombok.Data;

/**
 * 爱的小金库账户摘要。
 *
 * <p>对应接口 {@code GET /v1/points/account}。余额只包含已确认入账的积分，
 * 尚未被对方确认的劳动放在 {@code pendingPoints}，不能用于兑换卡券。</p>
 */
@Data
public class PointsAccountVO {

    /** 当前可用积分余额，兑换卡券时只能使用这部分积分。 */
    private Integer balance;

    /** 累计获得的积分总数，包含劳动、连续奖励和卡券结算奖励。 */
    private Long totalEarned;

    /** 累计消耗的积分总数，包含兑换卡券和卡券未完成扣分。 */
    private Long totalSpent;

    /** 已打卡但尚未被对方确认的待入账积分，不计入 balance。 */
    private Integer pendingPoints;

    /** 当前用户已确认的连续做饭天数。 */
    private Integer cookStreak;

    /** 当前用户已确认的连续刷碗天数。 */
    private Integer washStreak;

    /** 空间内另一名成员的昵称，用于展示“和谁一起攒”。 */
    private String partnerName;
}
