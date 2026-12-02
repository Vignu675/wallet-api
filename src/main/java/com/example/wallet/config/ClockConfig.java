package com.example.wallet.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    /** Injected everywhere time is needed so tests can control it. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
