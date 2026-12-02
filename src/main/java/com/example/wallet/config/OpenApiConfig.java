package com.example.wallet.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String SCHEME = "ApiKeyAuth";

    @Bean
    public OpenAPI walletOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Wallet API").version("v1").description("""
                        Accounts hold a balance in paise (integer minor units, 100 paise = 1 INR).
                        Click **Authorize** and enter your API key (sent as the `X-API-Key` header).
                        Deposits, withdrawals and transfers require an `Idempotency-Key` header: \
                        repeat a request with the same key and payload and you get the original response \
                        (header `Idempotent-Replayed: true`) with no second effect."""))
                .components(new Components().addSecuritySchemes(SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER).name("X-API-Key")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME));
    }
}
