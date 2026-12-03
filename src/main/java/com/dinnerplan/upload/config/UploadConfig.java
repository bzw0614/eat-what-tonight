package com.dinnerplan.upload.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import jakarta.servlet.MultipartConfigElement;

@Configuration
@RequiredArgsConstructor
public class UploadConfig {

    private final UploadProperties properties;

    /**
     * 不把上传大小写死在 application.yml，避免本地配置泄露时丢失上传能力。
     */
    @Bean
    public MultipartConfigElement multipartConfigElement() {
        long maxFile = properties.getMaxBytes();
        MultipartConfigFactory factory = new MultipartConfigFactory();
        factory.setMaxFileSize(DataSize.ofBytes(maxFile));
        factory.setMaxRequestSize(DataSize.ofBytes(maxFile + 1024 * 1024));
        return factory.createMultipartConfig();
    }
}
