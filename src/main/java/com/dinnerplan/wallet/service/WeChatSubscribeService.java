package com.dinnerplan.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dinnerplan.config.WxProperties;
import com.dinnerplan.user.mapper.AppUserMapper;
import com.dinnerplan.user.model.AppUser;
import com.dinnerplan.wallet.mapper.WechatSubscriptionMapper;
import com.dinnerplan.wallet.model.Notification;
import com.dinnerplan.wallet.model.WechatSubscription;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * 微信订阅消息发送。
 *
 * <p>三类模板的字段不同：
 * 劳动：thing1 / time2 / thing12；
 * 卡券接受/拒绝：thing13 / date8 / thing6；
 * 卡券完成：thing1 / time2 / thing3。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WeChatSubscribeService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm yyyy-MM-dd");

    private final WxProperties wxProperties;
    private final AppUserMapper appUserMapper;
    private final WechatSubscriptionMapper subscriptionMapper;
    private final ObjectMapper objectMapper;

    private final RestClient restClient = createRestClient();

    private static RestClient createRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        return RestClient.builder().requestFactory(factory).build();
    }

    private volatile String accessToken;
    private volatile long accessTokenExpiresAt;

    /**
     * 尝试发送一条微信订阅消息；没有模板、没有授权或发送失败都会直接返回。
     */
    public void send(Notification notification) {
        TemplateSpec spec = templateSpec(notification.getType());
        if (spec == null || spec.templateId() == null || spec.templateId().isBlank()) {
            return;
        }
        String templateId = spec.templateId();

        WechatSubscription subscription = subscriptionMapper.selectOne(
                new LambdaQueryWrapper<WechatSubscription>()
                        .eq(WechatSubscription::getUserId, notification.getRecipientUserId())
                        .eq(WechatSubscription::getTemplateId, templateId));
        if (subscription == null || subscription.getUsedAt() != null) {
            return;
        }

        AppUser user = appUserMapper.selectById(notification.getRecipientUserId());
        if (user == null || user.getOpenid() == null || user.getOpenid().isBlank()) {
            return;
        }

        try {
            String token = accessToken();
            if (token == null) {
                return;
            }

            Map<String, Object> data = new LinkedHashMap<>();
            data.put(spec.titleKey(), Map.of("value",
                    shorten(notification.getTitle(), 20)));
            data.put(spec.timeKey(), Map.of("value",
                    formatTime(spec.timeKey(), notification.getScheduledAt())));
            data.put(spec.remarkKey(), Map.of("value",
                    shorten(notification.getContent(), 20)));

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("touser", user.getOpenid());
            body.put("template_id", templateId);
            body.put("page", wxProperties.getSubscribePage());
            body.put("lang", "zh_CN");
            body.put("data", data);

            String response = restClient.post()
                    .uri("https://api.weixin.qq.com/cgi-bin/message/subscribe/send?access_token={token}", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode json = objectMapper.readTree(response == null ? "{}" : response);
            int errcode = json.path("errcode").asInt(0);
            if (errcode != 0) {
                log.warn("微信订阅消息发送失败: errcode={}, errmsg={}",
                        errcode, json.path("errmsg").asText(""));
                return;
            }

            subscription.setUsedAt(LocalDateTime.now(ZONE));
            subscriptionMapper.updateById(subscription);
        } catch (Exception ex) {
            // 微信失败不影响站内通知
            log.warn("微信订阅消息发送异常: userId={}", notification.getRecipientUserId(), ex);
        }
    }

    private TemplateSpec templateSpec(String type) {
        return switch (type) {
            case "CHORE_CONFIRM" -> new TemplateSpec(
                    wxProperties.getChoreTemplateId(), "thing1", "time2", "thing12");
            case "COUPON_ACCEPT", "COUPON_REJECT" -> new TemplateSpec(
                    wxProperties.getCouponAcceptTemplateId(), "thing13", "date8", "thing6");
            case "COUPON_COMPLETE" -> new TemplateSpec(
                    wxProperties.getCouponCompleteTemplateId(), "thing1", "time2", "thing3");
            default -> null;
        };
    }

    private record TemplateSpec(String templateId, String titleKey,
                                String timeKey, String remarkKey) {
    }

    private String accessToken() throws Exception {
        long now = System.currentTimeMillis();
        if (accessToken != null && now < accessTokenExpiresAt) {
            return accessToken;
        }
        synchronized (this) {
            if (accessToken != null && now < accessTokenExpiresAt) {
                return accessToken;
            }
            if (wxProperties.getAppId() == null || wxProperties.getAppId().isBlank()
                    || wxProperties.getAppSecret() == null || wxProperties.getAppSecret().isBlank()) {
                return null;
            }

            JsonNode json = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .scheme("https")
                            .host("api.weixin.qq.com")
                            .path("/cgi-bin/token")
                            .queryParam("grant_type", "client_credential")
                            .queryParam("appid", wxProperties.getAppId())
                            .queryParam("secret", wxProperties.getAppSecret())
                            .build())
                    .retrieve()
                    .body(JsonNode.class);

            if (json == null || json.path("access_token").asText("").isBlank()) {
                log.warn("微信 access_token 获取失败: errcode={}, errmsg={}",
                        json == null ? -1 : json.path("errcode").asInt(-1),
                        json == null ? "" : json.path("errmsg").asText(""));
                return null;
            }
            accessToken = json.path("access_token").asText();
            int expiresIn = json.path("expires_in").asInt(7200);
            accessTokenExpiresAt = System.currentTimeMillis() + (expiresIn - 300L) * 1000;
            return accessToken;
        }
    }

    private String formatTime(String fieldKey, LocalDateTime time) {
        if (time == null) {
            return "";
        }
        return fieldKey.startsWith("date")
                ? time.format(DATE_FORMAT)
                : time.format(TIME_FORMAT);
    }

    private String shorten(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
