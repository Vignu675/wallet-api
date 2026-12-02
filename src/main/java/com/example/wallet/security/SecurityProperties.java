package com.example.wallet.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param apiKeys accepted API keys, bound from the comma-separated {@code WALLET_API_KEYS} environment
 *                variable. Never hardcoded; if empty, every /api request is rejected (fail closed).
 */
@ConfigurationProperties(prefix = "wallet.security")
public record SecurityProperties(List<String> apiKeys) {

    public SecurityProperties {
        apiKeys = apiKeys == null ? List.of() : apiKeys.stream().map(String::strip).filter(k -> !k.isEmpty()).toList();
    }
}
