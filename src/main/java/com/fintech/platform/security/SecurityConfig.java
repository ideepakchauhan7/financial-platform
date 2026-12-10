package com.fintech.platform.security;

import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.authentication.dao.DaoAuthenticationProvider;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

import org.springframework.security.core.userdetails.*;
import org.springframework.beans.factory.annotation.Value;

import org.springframework.security.authorization.AuthorizationDecision;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;

import org.springframework.security.web.access.AccessDeniedHandler;

import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;

import java.util.Map;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import org.springframework.security.crypto.password.DelegatingPasswordEncoder;

import java.util.List;

import org.springframework.security.authentication.AuthenticationManager;

import org.springframework.security.authentication.ProviderManager;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(proxyTargetClass = true)
public class SecurityConfig {
    // Password hashing and verification
    @Bean
    PasswordEncoder passwordEncoder() {
        PasswordEncoder bcrypt = new BCryptPasswordEncoder(10);

        PasswordEncoder argon2id = new Argon2PasswordEncoder(16, // Salt length in bytes
                32, // Hash length in bytes
                1, // Parallelism
                19456, // Memory in KiB (19 MiB)
                2);
        return new DelegatingPasswordEncoder("argon2id", Map.of("bcrypt", bcrypt, "argon2id", argon2id));
    }

    // Load users directly from the postgreSQL
    @Bean
    UserDetailsService userDetailsService(JdbcTemplate jdbc) {
        return username -> jdbc.query("""
                SELECT username,password_hash,role,enabled FROM app_users WHERE username= ?
                """, (rs, rowNum) -> User.withUsername(rs.getString("username"))
                .password(rs.getString("password_hash"))
                .roles(rs.getString("role"))
                .disabled(!rs.getBoolean("enabled"))
                .build(),
                username).stream().findFirst()
                .orElseThrow(() -> new UsernameNotFoundException("Invlaid Credentials"));
    }

    @Bean
    AuthenticationManager authenticationManager(
            DaoAuthenticationProvider provider,
            LoginAttempts attempts) {

        return new ProviderManager(
                List.of(
                        new GuardedAuthenticationProvider(
                                provider,
                                attempts)));
    }

    // Configure username-password verification
    @Bean
    DaoAuthenticationProvider authenticationProvider(UserDetailsService users, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return provider;
    }

    // Authentication failure response
    @Bean
    AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, exception) -> {
            response.setStatus(401);
            response.setHeader("WWW-Authenticate", "Basic realm=\"Financial Platform\"");
            response.setContentType("application/json");
            response.getWriter().write("""
                    {"code" : "UNAUTHENTICATED",
                    "message":"Valid authentication is required"}
                    """);
        };
    }

    // Authorication failure response
    @Bean
    AccessDeniedHandler accessDeniedHandler() {
        return (request, response, exception) -> {
            response.setStatus(403);
            response.setContentType("application/json");
            response.getWriter().write("""
                    {"code":"ACCESS_DENIED",
                    "message":"Access denied"}
                    """);
        };
    }

    // Configure request security

    @Bean
    @Profile("!keycloak")
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthenticationEntryPoint entryPoint,
            AccessDeniedHandler denied,
            JwtAuthenticationConverter converter,
            @Value("${app.docs.enabled:false}") boolean docsEnabled)
            throws Exception {

        http

                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth

                        .dispatcherTypeMatchers(
                                DispatcherType.ERROR)
                        .permitAll()

                        .requestMatchers(
                                HttpMethod.POST,

                                "/api/auth/register",
                                "/api/auth/login",
                                "/api/auth/refresh"

                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.POST,

                                "/api/auth/password",
                                "/api/auth/logout"

                        ).authenticated()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/customers")
                        .hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/accounts/search")
                        .hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/accounts")
                        .authenticated()

                        .requestMatchers(
                                HttpMethod.GET,

                                "/api/customers/*",
                                "/api/customers/*/accounts",

                                "/api/accounts/*",
                                "/api/accounts/*/details",

                                "/api/accounts/*/transfers",
                                "/api/accounts/*/transfers/slice",
                                "/api/accounts/*/transfers/cursor",

                                "/api/accounts/*/reports/monthly-outgoing"

                        ).authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/transfers")
                        .hasRole("CUSTOMER")
                        .requestMatchers(
                                HttpMethod.GET,

                                "/v3/api-docs",

                                "/v3/api-docs.yaml",

                                "/v3/api-docs/**",

                                "/swagger-ui.html",

                                "/swagger-ui/**"

                        ).access(
                                (authentication, context) -> new AuthorizationDecision(docsEnabled))

                        .anyRequest().denyAll())

                .oauth2ResourceServer(oauth -> oauth

                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(converter))

                        .authenticationEntryPoint(entryPoint)

                        .accessDeniedHandler(denied))

                .exceptionHandling(errors -> errors

                        .authenticationEntryPoint(entryPoint)

                        .accessDeniedHandler(denied))

                .csrf(csrf -> csrf.disable())

                .requestCache(cache -> cache.disable())

                .httpBasic(basic -> basic.disable())

                .formLogin(form -> form.disable())

                .logout(logout -> logout.disable());

        return http.build();
    }

}