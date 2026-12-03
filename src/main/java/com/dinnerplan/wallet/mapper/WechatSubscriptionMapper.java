package com.dinnerplan.wallet.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dinnerplan.wallet.model.WechatSubscription;
import org.apache.ibatis.annotations.Mapper;

/**
 * 微信订阅消息授权 Mapper。
 */
@Mapper
public interface WechatSubscriptionMapper extends BaseMapper<WechatSubscription> {
}
