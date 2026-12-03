package com.dinnerplan.wallet.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 积分流水，对应表 {@code point_transaction}。
 *
 * <p>流水只追加不修改；amount 正数为收入，负数为支出。</p>
 */
@Data
@TableName("point_transaction")
public class PointTransaction {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long spaceId;
    private Long userId;
    private String entryType;
    private Integer amount;
    private Integer balanceAfter;
    private String bizType;
    private Long bizId;
    private String groupNo;
    private Long counterpartyUserId;
    private String remark;
    private LocalDateTime createdAt;
}
