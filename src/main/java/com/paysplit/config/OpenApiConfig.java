package com.paysplit.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    public static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI paySplitOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("PaySplit API")
                        .version("v1")
                        .description("""
                                Routes a **simulated** salary into user-defined destinations every pay cycle and keeps a
                                double-entry record of every movement. Educational sandbox: no real money, bank or provider.

                                Money is sent and returned as JSON strings with 2 decimals (e.g. `"600000.00"`), currency NGN.
                                Errors use RFC 9457 Problem Details with a stable `code` and a `correlationId`.
                                Authenticate with `POST /api/v1/auth/login` and send `Authorization: Bearer <accessToken>`.""")
                        .license(new License().name("Educational use")))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
