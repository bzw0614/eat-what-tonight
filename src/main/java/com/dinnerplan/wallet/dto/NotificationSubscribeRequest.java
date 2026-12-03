package com.dinnerplan.wallet.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

/**
 * 微信订阅消息授权记录请求。
 *
 * <p>前端调用 uni.requestSubscribeMessage 后，把用户点击“允许”的模板 ID 上报。
 * 后端只保存授权事实，不能把用户拒绝的模板当作已授权。</p>
 */
@Data
public class NotificationSubscribeRequest {

    /** 用户已同意的微信订阅消息模板 ID，最多 10 个。 */
    @NotEmpty(message = "templateIds 不能为空")
    @Size(max = 10, message = "templateIds 过多")
    private List<String> templateIds;
}
