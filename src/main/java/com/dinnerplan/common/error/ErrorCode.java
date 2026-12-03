package com.dinnerplan.common.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;



@Getter
public enum ErrorCode {

    SUCCESS(0, HttpStatus.OK, "ok"),
    INVALID_PARAM(40001, HttpStatus.BAD_REQUEST, "参数校验失败"),
    UNAUTHORIZED(40101, HttpStatus.UNAUTHORIZED, "未登录或登录已过期"),
    WX_LOGIN_FAILED(40102, HttpStatus.UNAUTHORIZED, "微信登录失败"),
    NOT_FOUND(40401, HttpStatus.NOT_FOUND, "资源不存在或无权访问"),
    INVALID_INVITE_CODE(40402, HttpStatus.NOT_FOUND, "邀请码无效"),
    NO_SPACE(40403, HttpStatus.NOT_FOUND, "尚未加入空间"),
    SPACE_FULL(40901, HttpStatus.CONFLICT, "空间已满"),
    ALREADY_IN_SPACE(40902, HttpStatus.CONFLICT, "已加入空间"),
    INVALID_STATE(40903, HttpStatus.CONFLICT, "当前状态不允许该操作"),
    VERSION_CONFLICT(40904, HttpStatus.CONFLICT, "数据已被修改"),
    PLAN_DATE_EXISTS(40905, HttpStatus.CONFLICT, "该日期已有计划"),
    POINT_ACCOUNT_EXISTS(40906, HttpStatus.CONFLICT, "积分账户不存在"),
    COUPON_EXISTS(40907, HttpStatus.CONFLICT, "卡券不存在"),
    ENOUGH_POINT(40908, HttpStatus.CONFLICT, "积分不足"),
    RATE_LIMITED(42901, HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试"),
    INTERNAL(50000, HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部错误");

    private final int code;
    private final HttpStatus httpStatus;
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }
}
