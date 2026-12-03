package com.dinnerplan.common.api;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.slf4j.MDC;



/**
 * 统一响应体。字段始终输出，空值为 null，不省略 key。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {

    private static final DateTimeFormatter TS_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private int code;
    private String message;
    private T data;
    private String requestId;
    private String timestamp;

    public static <T> ApiResponse<T> ok(T data) {
        return build(0, "ok", data);
    }

    public static <T> ApiResponse<T> ok() {
        return build(0, "ok", null);
    }

    public static <T> ApiResponse<T> error(int code, String message, T data) {
        return build(code, message, data);
    }

    private static <T> ApiResponse<T> build(int code, String message, T data) {
        String requestId = MDC.get("requestId");
        return new ApiResponse<>(code, message, data,
                requestId == null ? "" : requestId,
                LocalDateTime.now(ZONE).format(TS_FORMAT));
    }
}
