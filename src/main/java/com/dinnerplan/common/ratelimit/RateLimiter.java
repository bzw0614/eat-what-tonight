package com.dinnerplan.common.ratelimit;

import com.dinnerplan.common.cache.CacheKeys;
import com.dinnerplan.common.cache.CacheService;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Redis 固定窗口限流。Redis 异常时放行，避免限流组件拖垮登录。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimiter {

    private static final DefaultRedisScript<Long> INCR_SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('INCR', KEYS[1]); "
                    + "if current == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; "
                    + "return current;",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final CacheService cacheService;

    @Value("${app.rate-limit.enabled:true}")
    private boolean enabled;

    @Value("${app.rate-limit.login-per-minute:60}")
    private int loginLimit;

    @Value("${app.rate-limit.join-user-per-minute:10}")
    private int joinUserLimit;

    @Value("${app.rate-limit.join-ip-per-minute:20}")
    private int joinIpLimit;

    public void checkLogin(HttpServletRequest request) {
        check(CacheKeys.loginRate(clientIp(request)), loginLimit);
    }

    public void checkJoin(Long userId, HttpServletRequest request) {
        check(CacheKeys.joinUserRate(userId), joinUserLimit);
        check(CacheKeys.joinIpRate(clientIp(request)), joinIpLimit);
    }

    private void check(String key, int limit) {
        if (!enabled || !cacheService.isEnabled() || limit <= 0) {
            return;
        }
        try {
            Long count = redisTemplate.execute(INCR_SCRIPT,
                    List.of(cacheService.key(key)), "60");
            if (count != null && count > limit) {
                throw new BizException(ErrorCode.RATE_LIMITED);
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Redis 限流不可用，放行请求: key={}", key, ex);
        }
    }

    private String clientIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()
                && ("127.0.0.1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote))) {
            return forwarded.split(",")[0].trim();
        }
        return remote == null ? "unknown" : remote;
    }
}
