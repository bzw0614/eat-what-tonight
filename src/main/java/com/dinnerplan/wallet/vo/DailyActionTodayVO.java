package com.dinnerplan.wallet.vo;

import java.time.LocalDate;
import java.util.List;
import lombok.Data;

/**
 * 首页“今晚谁劳动”聚合响应，对应 {@code GET /v1/daily-actions/today}。
 */
@Data
public class DailyActionTodayVO {

    /** 当前业务日期，使用 Asia/Shanghai 时区。 */
    private LocalDate date;

    /** 当天做饭和刷碗两个动作的记录；没有认领的动作可以返回 id=null 的占位项。 */
    private List<DailyActionVO> actions;

    /** 空间内另一名成员等待当前用户确认的历史劳动记录。 */
    private List<DailyActionVO> pendingConfirmations;
}
