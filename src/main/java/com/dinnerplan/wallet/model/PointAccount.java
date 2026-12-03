package com.dinnerplan.wallet.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 用户积分账户，对应表 {@code point_account}。
 *
 * <p>主键是 user_id，不是自增 id；一个用户只有一条账户记录。</p>
 */
@Data
@TableName("point_account")
public class PointAccount {

    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;

    private Long spaceId;
    private Integer balance;
    private Long totalEarned;
    private Long totalSpent;
    private Integer version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
