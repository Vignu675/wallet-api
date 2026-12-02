package com.example.wallet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Makes every MockMvc request in the tests authenticate with the first test key unless it sets its own header. */
@Configuration
public class TestMockMvcConfig {

    public static final String KEY_ALPHA = "test-key-alpha-for-tests-only";
    public static final String KEY_BETA = "test-key-beta-for-tests-only";

    @Bean
    MockMvcBuilderCustomizer defaultApiKey() {
        return builder -> builder.defaultRequest(get("/").header("X-API-Key", KEY_ALPHA));
    }
}
