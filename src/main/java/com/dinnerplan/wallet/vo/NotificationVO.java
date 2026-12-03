package com.dinnerplan.wallet.vo;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 站内通知展示对象，对应 {@code GET /v1/notifications}。
 *
 * <p>微信订阅消息只是通知渠道之一；无论微信是否授权，站内通知都应可查询。</p>
 */
@Data
public class NotificationVO {

    /** 通知主键。 */
    private Long id;

    /** 通知类型，例如 CHORE_CONFIRM、COUPON_ACCEPT、COUPON_COMPLETE。 */
    private String type;

    /** 通知标题。 */
    private String title;

    /** 通知正文。 */
    private String content;

    /** 业务对象类型，例如 DAILY_CHORE 或 USER_COUPON。 */
    private String bizType;

    /** 业务对象 ID，用于前端跳转。 */
    private Long bizId;

    /** 通知状态：PENDING（待发送）、SENT（已发送）、READ（已读）、CANCELLED（已取消）。 */
    private String status;

    /** 计划发送时间，用于“次日确认”和“三天后确认”等延迟通知。 */
    private LocalDateTime scheduledAt;

    /** 用户阅读时间；未读时为 null。 */
    private LocalDateTime readAt;

    /** 通知创建时间。 */
    private LocalDateTime createdAt;
}
