package com.dinnerplan.auth;




/**
 * 当前登录用户（仅保存 userId，空间归属每次从数据库推导）。
 */
public record LoginUser(Long userId) {
}
