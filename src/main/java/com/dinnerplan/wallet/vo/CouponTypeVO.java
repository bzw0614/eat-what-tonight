package com.dinnerplan.wallet.vo;

import lombok.Data;

/**
 * 兑换商城的卡券类型。
 *
 * <p>对应 {@code GET /v1/coupons/mall}。卡券不使用图标，前端以名称和说明展示。</p>
 */
@Data
public class CouponTypeVO {

    /** 卡券类型主键，用于兑换接口路径。 */
    private Long id;

    /** 卡券稳定编码，例如 WASH、HUG、DATE。 */
    private String code;

    /** 卡券名称，例如“洗碗券”。 */
    private String name;

    /** 卡券说明，说明使用后对方需要做什么。 */
    private String description;

    /** 兑换所需积分，也是后续 20% 奖励和 40% 扣分的计算基数。 */
    private Integer pointsPrice;

    /** 商城排序，数值越小越靠前。 */
    private Integer sort;
}
