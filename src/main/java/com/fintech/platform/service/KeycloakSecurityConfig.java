
package com.fintech.platform.security;

import jakarta.servlet.DispatcherType;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation
    .web.builders.HttpSecurity;

import org.springframework.security.config.http
    .SessionCreationPolicy;

import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;

import org.springframework.security.oauth2.jose.jws
    .SignatureAlgorithm;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import org.springframework.web.cors.*;

import java.time.Instant;
import java.util.List;

@Configuration
@Profile("keycloak")
public class KeycloakSecurityConfig {

    @Bean
    JwtDecoder keycloakJwtDecoder(

        @Value("${app.keycloak.issuer}")
        String issuer,

        @Value("${app.keycloak.jwks-uri}")
        String jwksUri,

        @Value("${app.keycloak.audience}")
        String audience

    ) {

        NimbusJwtDecoder decoder =
            NimbusJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();

        OAuth2TokenValidator<Jwt> applicationClaims =
            jwt -> {

                boolean valid =

                    jwt.getExpiresAt() != null

                    && jwt.getExpiresAt()
                          .isAfter(Instant.now())

                    && jwt.getSubject() != null

                    && !jwt.getSubject().isBlank()

                    && jwt.getAudience() != null

                    && jwt.getAudience().contains(audience)

                    && "Bearer".equals(
                        jwt.getClaimAsString("typ")
                    )

                    && List.of(
                        "finance-cli",
                        "risk-service"
                    ).contains(
                        jwt.getClaimAsString("azp") == null
                            ? ""
                            : jwt.getClaimAsString("azp")
                    );

                return valid

                    ? OAuth2TokenValidatorResult.success()

                    : OAuth2TokenValidatorResult.failure(
                        new OAuth2Error(
                            "invalid_token",
                            "Invalid financial access token",
                            null
                        )
                    );
            };

        decoder.setJwtValidator(
            new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(
                    issuer
                ),
                applicationClaims
            )
        );

        return decoder;
    }


    @Bean
    CorsConfigurationSource corsConfigurationSource(

        @Value("${app.cors.allowed-origin}")
        String allowedOrigin

    ) {

        var config = new CorsConfiguration();

        config.setAllowedOrigins(
            List.of(allowedOrigin)
        );

        config.setAllowedMethods(
            List.of("GET", "POST", "OPTIONS")
        );

        config.setAllowedHeaders(
            List.of("Authorization", "Content-Type")
        );

        config.setAllowCredentials(false);

        config.setMaxAge(600L);

        var source =
            new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration(
            "/api/**",
            config
        );

        return source;
    }


    @Bean
    SecurityFilterChain keycloakSecurityFilterChain(

            HttpSecurity http,

            JwtDecoder decoder,

            KeycloakPrincipalConverter converter,

            @Qualifier("corsConfigurationSource") CorsConfigurationSource cors,

            AuthenticationEntryPoint entryPoint,

            AccessDeniedHandler denied

    ) throws Exception {

        http

            .sessionManagement(session -> session
                .sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .cors(c -> c.configurationSource(cors))

            .authorizeHttpRequests(auth -> auth

                .dispatcherTypeMatchers(
                    DispatcherType.ERROR
                ).permitAll()

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/risk/summary"
                ).hasAuthority("PERM_RISK_READ")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/accounts/search"
                ).hasAuthority("PERM_ACCOUNT_SEARCH")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/customers"
                ).hasAuthority("PERM_CUSTOMER_CREATE")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/accounts"
                ).hasAuthority("PERM_ACCOUNT_OPEN")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/customers/*"
                ).hasAuthority("PERM_CUSTOMER_READ")

                .requestMatchers(
                    HttpMethod.GET,

                    "/api/customers/*/accounts",

                    "/api/accounts/*",

                    "/api/accounts/*/details",

                    "/api/accounts/*/transfers",

                    "/api/accounts/*/transfers/slice",

                    "/api/accounts/*/transfers/cursor",

                    "/api/accounts/*/reports/monthly-outgoing"

                ).hasAuthority("PERM_ACCOUNT_READ")

                .anyRequest().denyAll()
            )

            .oauth2ResourceServer(oauth -> oauth

                .jwt(jwt -> jwt
                    .decoder(decoder)
                    .jwtAuthenticationConverter(converter)
                )

                .authenticationEntryPoint(entryPoint)

                .accessDeniedHandler(denied)
            )

            .exceptionHandling(errors -> errors

                .authenticationEntryPoint(entryPoint)

                .accessDeniedHandler(denied)
            )

            .csrf(csrf -> csrf.disable())

            .requestCache(cache -> cache.disable())

            .httpBasic(basic -> basic.disable())

            .formLogin(form -> form.disable())

            .logout(logout -> logout.disable());

        return http.build();
    }
}
