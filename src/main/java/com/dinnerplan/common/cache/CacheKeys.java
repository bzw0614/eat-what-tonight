package com.dinnerplan.common.cache;

/**
 * 统一 Redis key 命名空间，避免散落的字符串拼接。
 */
public final class CacheKeys {

    private static final String VERSION = "v1";

    private CacheKeys() {
    }

    public static String memberSpace(Long userId) {
        return VERSION + ":space:member:" + userId;
    }

    public static String categories(Long spaceId) {
        return VERSION + ":space:" + spaceId + ":categories";
    }

    public static String ingredients(Long spaceId) {
        return VERSION + ":space:" + spaceId + ":ingredients";
    }

    public static String loginRate(String ip) {
        return VERSION + ":rate:login:ip:" + ip;
    }

    public static String joinUserRate(Long userId) {
        return VERSION + ":rate:join:user:" + userId;
    }

    public static String joinIpRate(String ip) {
        return VERSION + ":rate:join:ip:" + ip;
    }

    public static String chore(Long spaceId,Long userId,String actionType) {
        return VERSION + ":chore:confirmed:" + spaceId + ":" + userId + ":" + actionType;
    }
}
