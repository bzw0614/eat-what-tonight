package com.dinnerplan.health.controller;

import com.dinnerplan.common.api.ApiResponse;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;



@Slf4j
@RestController
@RequestMapping("/v1/health")
@RequiredArgsConstructor
public class HealthController {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbcTemplate;

    @GetMapping
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        String db = "UP";
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
        } catch (Exception ex) {
            db = "DOWN";
            log.error("健康检查数据库不可用: {}", ex.getMessage());
        }
        data.put("status", "UP");
        data.put("db", db);
        data.put("time", LocalDateTime.now(ZoneId.of("Asia/Shanghai")).format(TS));
        return ApiResponse.ok(data);
    }
}
