package com.clinic.ai;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Data
@Component
@ConfigurationProperties(prefix = "ai")
public class AiProperties {
    private boolean enabled = true;
    private String baseUrl = "";
    private String apiKey = "";
    private String model = "deepseek-flash";
    private int timeoutSeconds = 60;
    private int maxHistoryMessages = 20;

    public boolean configured() {
        return enabled && StringUtils.hasText(apiKey) && StringUtils.hasText(baseUrl)
                && StringUtils.hasText(model);
    }
}
