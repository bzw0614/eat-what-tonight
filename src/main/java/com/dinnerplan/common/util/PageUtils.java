package com.dinnerplan.common.util;

import com.dinnerplan.common.constant.Limits;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;



/**
 * 分页参数归一化：page 从 1 开始，size 默认 10、最大 50。
 */
public final class PageUtils {

    private PageUtils() {
    }

    public static int normalizePage(Integer page) {
        if (page == null || page < 1) {
            return Limits.DEFAULT_PAGE;
        }
        return page;
    }

    public static int normalizeSize(Integer size) {
        if (size == null) {
            return Limits.DEFAULT_PAGE_SIZE;
        }
        if (size < 1) {
            throw new BizException(ErrorCode.INVALID_PARAM, "size 必须大于 0");
        }
        return Math.min(size, Limits.MAX_PAGE_SIZE);
    }

    public static int offset(int page, int size) {
        return (page - 1) * size;
    }
}
