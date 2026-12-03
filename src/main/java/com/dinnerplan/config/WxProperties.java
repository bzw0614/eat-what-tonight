package com.dinnerplan.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;



@Data
@ConfigurationProperties(prefix = "app.wx")
public class WxProperties {

    private String appId = "";
    private String appSecret = "";
    private boolean mockEnabled = false;

    /** 订阅消息模板：劳动待确认 */
    private String choreTemplateId = "";
    /** 订阅消息模板：卡券待接受 */
    private String couponAcceptTemplateId = "";
    /** 订阅消息模板：卡券待确认完成 */
    private String couponCompleteTemplateId = "";
    /** 订阅消息点击后打开的小程序页面 */
    private String subscribePage = "pages/wallet/index";
}
