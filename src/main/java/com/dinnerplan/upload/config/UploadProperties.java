package com.dinnerplan.upload.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.upload")
public class UploadProperties {

    private String dir = "./uploads";
    private String publicPrefix = "/uploads";
    private long maxBytes = 5 * 1024 * 1024;
    private int maxDimension = 1600;
}
