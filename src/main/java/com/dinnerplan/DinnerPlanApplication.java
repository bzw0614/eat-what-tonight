package com.dinnerplan;

import java.util.TimeZone;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;



@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
@MapperScan("com.dinnerplan")
public class DinnerPlanApplication {

    public static void main(String[] args) {
        // 业务时间统一按 Asia/Shanghai 生成，避免服务器时区不同导致日期/时间偏差
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        SpringApplication.run(DinnerPlanApplication.class, args);
    }
}
