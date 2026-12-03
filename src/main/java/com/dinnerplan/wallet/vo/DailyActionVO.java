package com.dinnerplan.wallet.vo;

import java.time.LocalDate;
import lombok.Data;

/**
 * 单条每日劳动记录，供首页“今晚谁劳动”和对方确认列表使用。
 *
 * <p>records 在对方确认前只是待确认记录，totalPoints 只在 CONFIRMED 后有值；
 * canClaim/canConfirm/canReject 由后端根据当前用户、状态和日期计算，前端不自行推断。</p>
 */
@Data
public class DailyActionVO {

    /** 劳动记录 ID；当天尚未认领时为 null。 */
    private Long id;

    /** 劳动类型：COOK（做饭）或 WASH（刷碗）。 */
    private String actionType;

    /** 劳动归属日期，使用 Asia/Shanghai 时区。 */
    private LocalDate actionDate;

    /** 认领劳动的用户昵称。 */
    private String userName;

    /** 认领劳动的用户头像；没有头像时前端显示昵称首字。 */
    private String userAvatar;

    /** 当前登录用户是否是该记录的认领人。 */
    private Boolean mine;

    /**
     * 记录状态。
     *
     * <p>PENDING_CONFIRMATION：待确认；CONFIRMED：已确认并已入账；
     * REJECTED：对方拒绝；EXPIRED：超过确认期限；CANCELLED：已取消。</p>
     */
    private String status;

    /** 基础积分，做饭默认为 15，刷碗默认为 10。 */
    private Integer basePoints;

    /** 本次连续天数带来的里程碑奖励，未确认时为 0。 */
    private Integer bonusPoints;

    /** 本次最终入账积分，未确认时为 0。 */
    private Integer totalPoints;

    /** 确认时记录的连续天数，未确认时为 0。 */
    private Integer streakDays;

    /** 当前用户现在是否可以认领该动作。 */
    private Boolean canClaim;

    /** 当前用户现在是否可以确认该记录；只有空间内另一名成员且状态为待确认时为 true。 */
    private Boolean canConfirm;

    /** 当前用户现在是否可以拒绝该记录；只有空间内另一名成员且状态为待确认时为 true。 */
    private Boolean canReject;
}
