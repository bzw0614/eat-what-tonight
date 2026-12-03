package com.dinnerplan.config;

import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;



/**
 * 启动安全校验：生产 profile 禁止 mock 登录，必须注入 JWT 密钥与微信参数。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppConfigValidator implements InitializingBean {

    private final Environment environment;
    private final JwtProperties jwtProperties;
    private final WxProperties wxProperties;

    @Override
    public void afterPropertiesSet() {
        boolean prod = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (!prod) {
            return;
        }
        if (wxProperties.isMockEnabled()) {
            throw new IllegalStateException("生产环境禁止开启 app.wx.mock-enabled");
        }
        if (jwtProperties.getSecret() == null || jwtProperties.getSecret().isBlank()) {
            throw new IllegalStateException("生产环境必须通过 APP_JWT_SECRET 提供 JWT 密钥");
        }
        if (wxProperties.getAppId() == null || wxProperties.getAppId().isBlank()
                || wxProperties.getAppSecret() == null || wxProperties.getAppSecret().isBlank()) {
            throw new IllegalStateException("生产环境必须提供 WX_APP_ID 与 WX_APP_SECRET");
        }
        log.info("生产配置校验通过");
    }
}
