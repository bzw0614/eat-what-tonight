package com.dinnerplan.wallet.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 微信订阅消息授权，对应表 {@code wechat_subscription}。
 *
 * <p>usedAt 为空表示这次授权还可以发送一次；发送成功后写入 usedAt。</p>
 */
@Data
@TableName("wechat_subscription")
public class WechatSubscription {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String templateId;
    private LocalDateTime acceptedAt;
    private LocalDateTime usedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
