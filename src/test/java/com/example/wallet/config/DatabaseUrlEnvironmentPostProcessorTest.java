package com.example.wallet.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DatabaseUrlEnvironmentPostProcessorTest {

    @Test
    void converts_host_style_url_into_jdbc_url_and_credentials() {
        var props = DatabaseUrlEnvironmentPostProcessor
                .convert("postgres://walletuser:s3cret@db.example.com:5433/walletdb").orElseThrow();

        assertThat(props).containsEntry("spring.datasource.url", "jdbc:postgresql://db.example.com:5433/walletdb")
                .containsEntry("spring.datasource.username", "walletuser")
                .containsEntry("spring.datasource.password", "s3cret");
    }

    @Test
    void defaults_the_port_and_keeps_query_parameters() {
        var props = DatabaseUrlEnvironmentPostProcessor
                .convert("postgresql://u:p@host/db?sslmode=require").orElseThrow();

        assertThat(props).containsEntry("spring.datasource.url", "jdbc:postgresql://host:5432/db?sslmode=require");
    }

    @Test
    void leaves_jdbc_urls_and_missing_values_alone() {
        assertThat(DatabaseUrlEnvironmentPostProcessor.convert("jdbc:postgresql://host:5432/db")).isEmpty();
        assertThat(DatabaseUrlEnvironmentPostProcessor.convert(null)).isEmpty();
    }
}
