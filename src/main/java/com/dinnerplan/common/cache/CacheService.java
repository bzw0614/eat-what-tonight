package com.dinnerplan.common.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Redis cache-aside helper.
 *
 * <p>Redis 只做加速层：任何读写异常都回退到数据库，不阻断主流程。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CacheService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.redis.enabled:true}")
    private boolean enabled;

    @Value("${app.redis.key-prefix:eatwhat:local}")
    private String keyPrefix;

    private static final LocalDate EPOCH = LocalDate.of(2026, 1, 1);

    private static final DefaultRedisScript<Long> STREAK_SCRIPT =
            new DefaultRedisScript<>(
                    "local key = KEYS[1] " +
                            "local today = tonumber(ARGV[1]) " +
                            "local start = today " +
                            "if redis.call('GETBIT', key, today) == 0 then " +
                            "  start = today - 1 " +
                            "end " +
                            "local count = 0 " +
                            "local i = start " +
                            "while i >= 0 and redis.call('GETBIT', key, i) == 1 do " +
                            "  count = count + 1 " +
                            "  i = i - 1 " +
                            "end " +
                            "return count",
                    Long.class);

    public boolean isEnabled() {
        return enabled;
    }

    public String key(String key) {
        return fullKey(key);
    }

    public <T> T get(String key, Class<T> type) {
        if (!enabled) {
            return null;
        }
        try {
            String value = redisTemplate.opsForValue().get(fullKey(key));
            return value == null ? null : objectMapper.readValue(value, type);
        } catch (Exception ex) {
            log.debug("Redis 缓存读取失败，key={}", key, ex);
            return null;
        }
    }

    public <T> T get(String key, TypeReference<T> type) {
        if (!enabled) {
            return null;
        }
        try {
            String value = redisTemplate.opsForValue().get(fullKey(key));
            return value == null ? null : objectMapper.readValue(value, type);
        } catch (Exception ex) {
            log.debug("Redis 缓存读取失败，key={}", key, ex);
            return null;
        }
    }

    public void set(String key, Object value, Duration ttl) {
        if (!enabled || value == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(value);
            redisTemplate.opsForValue().set(fullKey(key), json, jitter(ttl));
        } catch (Exception ex) {
            log.debug("Redis 缓存写入失败，key={}", key, ex);
        }
    }

    public void delete(String key) {
        if (!enabled) {
            return;
        }
        try {
            redisTemplate.delete(fullKey(key));
        } catch (Exception ex) {
            log.debug("Redis 缓存删除失败，key={}", key, ex);
        }
    }

    /**
     * 事务提交后再删缓存，避免事务回滚时读取到旧数据。
     */
    public void deleteAfterCommit(String key) {
        if (!enabled) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete(key);
                }
            });
        } else {
            delete(key);
        }
    }

    private String fullKey(String key) {
        String prefix = keyPrefix == null ? "" : keyPrefix.trim();
        if (prefix.endsWith(":")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix.isEmpty() ? key : prefix + ":" + key;
    }

    private Duration jitter(Duration ttl) {
        if (ttl == null || ttl.getSeconds() < 60) {
            return ttl;
        }
        return ttl.plusSeconds(ThreadLocalRandom.current().nextLong(0, 31));
    }
    // 确认劳动后标记当天
    public void markedConfirmed(String key, LocalDate date) {
        if (!enabled || key == null || date == null) {
            return;
        }
        long offset = ChronoUnit.DAYS.between(EPOCH, date);
        redisTemplate.opsForValue().setBit(fullKey(key), offset, true);
    }

    // 获取连续签到天数；Redis 不可用时由调用方回源 MySQL
    public int getStreak(String key) {
        if (!enabled) {
            throw new IllegalStateException("Redis disabled");
        }
        long todayOffset = ChronoUnit.DAYS.between(EPOCH, LocalDate.now());
        Long streak = redisTemplate.execute(
                STREAK_SCRIPT,
                List.of(fullKey(key)),
                String.valueOf(todayOffset)
        );
        return streak == null ? 0 : streak.intValue();
    }
}
