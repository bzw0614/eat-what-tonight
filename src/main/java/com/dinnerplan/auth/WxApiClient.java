package com.dinnerplan.auth;

import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.config.WxProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;



/**
 * 微信 code2Session 客户端。local profile 可开启 mock 登录（生产启动校验拒绝）。
 */
@Slf4j
@Component
public class WxApiClient {

    private final WxProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public WxApiClient(WxProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * @return 微信 openid；不记录、不返回 session_key。
     */
    public String code2Session(String code) {
        if (properties.isMockEnabled() && code.startsWith("mock:")) {
            String suffix = code.substring("mock:".length()).trim();
            if (suffix.isEmpty() || suffix.length() > 50) {
                throw new BizException(ErrorCode.WX_LOGIN_FAILED, "mock code 格式错误");
            }
            return "mock_" + suffix;
        }
        if (properties.getAppId() == null || properties.getAppId().isBlank()
                || properties.getAppSecret() == null || properties.getAppSecret().isBlank()) {
            log.warn("微信登录未配置 AppID/AppSecret");
            throw new BizException(ErrorCode.WX_LOGIN_FAILED, "服务端未配置微信登录参数");
        }

        String body;
        try {
            body = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .scheme("https")
                            .host("api.weixin.qq.com")
                            .path("/sns/jscode2session")
                            .queryParam("appid", properties.getAppId())
                            .queryParam("secret", properties.getAppSecret())
                            .queryParam("js_code", code)
                            .queryParam("grant_type", "authorization_code")
                            .build())
                    .retrieve()
                    .body(String.class);
        } catch (Exception ex) {
            log.warn("调用微信 code2Session 失败: {}", ex.getClass().getSimpleName());
            throw new BizException(ErrorCode.WX_LOGIN_FAILED, "微信接口调用失败");
        }

        try {
            JsonNode json = objectMapper.readTree(body == null ? "{}" : body);
            int errcode = json.path("errcode").asInt(0);
            String openid = json.path("openid").asText("");
            if (errcode != 0 || openid.isBlank()) {
                log.warn("微信登录返回错误 errcode={}, errmsg={}", errcode, json.path("errmsg").asText(""));
                throw new BizException(ErrorCode.WX_LOGIN_FAILED);
            }
            return openid;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.WX_LOGIN_FAILED, "微信返回数据无法解析");
        }
    }
}
