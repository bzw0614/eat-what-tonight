package com.dinnerplan.wallet.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 用户持有的卡券，对应表 {@code user_coupon}。
 */
@Data
@TableName("user_coupon")
public class UserCoupon {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long spaceId;
    private Long ownerUserId;
    private Long couponTypeId;
    private Integer pointsCost;
    private String status;
    private String requestNo;
    private Long counterpartyUserId;
    private String rejectReason;
    private LocalDateTime redeemedAt;
    private LocalDateTime usedAt;
    private LocalDateTime acceptedAt;
    private Long acceptedByUserId;
    private LocalDateTime completionDueAt;
    private LocalDateTime completionConfirmDeadline;
    private String completionResult;
    private LocalDateTime completedAt;
    private LocalDateTime settledAt;
    private String settlementGroupNo;
    private Integer version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
