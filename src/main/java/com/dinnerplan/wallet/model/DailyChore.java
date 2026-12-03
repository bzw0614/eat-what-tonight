package com.dinnerplan.wallet.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 每日做饭/刷碗记录，对应表 {@code daily_chore}。
 *
 * <p>积分要等对方确认后才入账；status=CONFIRMED 的记录才参与连续天数和积分流水。</p>
 */
@Data
@TableName("daily_chore")
public class DailyChore {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long spaceId;
    private Long userId;
    private String actionType;
    private LocalDate actionDate;
    private String status;
    private Integer basePoints;
    private Integer bonusPoints;
    private Integer totalPoints;
    private Integer streakDays;
    private Long confirmerUserId;
    private LocalDateTime confirmAvailableAt;
    private LocalDateTime confirmDeadline;
    private LocalDateTime confirmedAt;
    private String rejectReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
