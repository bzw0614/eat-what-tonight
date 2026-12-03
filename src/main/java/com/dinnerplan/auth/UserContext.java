package com.dinnerplan.auth;

import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;



/**
 * 请求级登录态。必须在 afterCompletion 清理，避免线程池串号。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser loginUser) {
        HOLDER.set(loginUser);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static Long requireUserId() {
        LoginUser loginUser = HOLDER.get();
        if (loginUser == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return loginUser.userId();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
