package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

@Data
@Component
@ConfigurationProperties(prefix = "pig.ai.onlyoffice")
public class AipptOnlyOfficeProperties {
    private String url = "http://localhost:8082";
    private String pigApiUrl = "http://host.docker.internal:9999/admin";
    private DataSize maxFileSize = DataSize.ofMegabytes(100);
    private Duration connectTimeout = Duration.ofSeconds(5);
    private Duration downloadTimeout = Duration.ofSeconds(30);
}
