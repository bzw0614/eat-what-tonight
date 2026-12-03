package com.dinnerplan.wallet.vo;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * 用户持有的卡券，供“我的卡券”列表和操作按钮使用。
 *
 * <p>同一张卡券对拥有者和执行人返回不同角色；前端只能依据 canUse/canAccept/
 * canReject/canConfirm 展示按钮，不能只根据 status 推断。</p>
 */
@Data
public class UserCouponVO {

    /** 用户卡券主键，用于使用、接受、拒绝和完成确认接口。 */
    private Long id;

    /** 对应的卡券类型 ID。 */
    private Long couponTypeId;

    /** 卡券类型编码。 */
    private String code;

    /** 卡券名称。 */
    private String name;

    /** 卡券说明。 */
    private String description;

    /** 兑换时的积分价格快照；后续结算以该值计算 20%/40%。 */
    private Integer pointsCost;

    /**
     * 卡券状态。
     *
     * <p>UNUSED：未使用；PENDING_ACCEPT：待对方接受；PENDING_COMPLETION：已接受、待确认完成；
     * COMPLETED：已完成；FAILED：未完成已结算；REJECTED：对方拒绝；EXPIRED：过期；
     * CANCELLED：已取消。</p>
     */
    private String status;

    /** 当前用户角色：OWNER（拥有者）或 TARGET（执行人）。 */
    private String role;

    /** 卡券拥有者昵称。 */
    private String ownerName;

    /** 执行人昵称；未指定时为 null。 */
    private String counterpartyName;

    /** 对方接受卡券的时间。 */
    private LocalDateTime acceptedAt;

    /** 接受后三天，通知拥有者确认是否完成的时间。 */
    private LocalDateTime completionDueAt;

    /** 当前用户是否可以使用该卡券：拥有者且状态为 UNUSED。 */
    private Boolean canUse;

    /** 当前用户是否可以接受：执行人且状态为 PENDING_ACCEPT。 */
    private Boolean canAccept;

    /** 当前用户是否可以拒绝：执行人且状态为 PENDING_ACCEPT。 */
    private Boolean canReject;

    /** 当前用户是否可以确认完成：拥有者且状态为 PENDING_COMPLETION，且已到 completionDueAt。 */
    private Boolean canConfirm;

    /** 卡券兑换时间。 */
    private LocalDateTime createdAt;
}
