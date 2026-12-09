
package com.fintech.platform.service;

import com.fintech.platform.dto.IdentityDtos.*;
import com.fintech.platform.security.PasswordPolicy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.authentication.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.stereotype.Service;

import org.springframework.transaction.support
    .TransactionTemplate;

import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
public class IdentityService {

    private static final Logger log =
        LoggerFactory.getLogger(IdentityService.class);

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final AuthenticationManager authenticationManager;
    private final TransactionTemplate transactions;

    public IdentityService(
            JdbcTemplate jdbc,
            PasswordEncoder encoder,
            AuthenticationManager authenticationManager,
            TransactionTemplate transactions) {

        this.jdbc = jdbc;
        this.encoder = encoder;
        this.authenticationManager = authenticationManager;
        this.transactions = transactions;
    }


    public RegistrationResponse register(
            RegisterRequest request) {

        PasswordPolicy.validateNewPassword(
            request.password()
        );

        String hash = encoder.encode(
            request.password()
        );

        RegistrationResponse registered =
            transactions.execute(status -> {

                Long customerId = jdbc.queryForObject("""
                    INSERT INTO customers
                        (name, email, created_at)
                    VALUES (?, ?, CURRENT_TIMESTAMP)
                    RETURNING id
                    """,
                    Long.class,
                    request.name().trim(),
                    request.email()
                           .trim()
                           .toLowerCase(Locale.ROOT)
                );

                jdbc.update("""
                    INSERT INTO app_users
                        (username, password_hash,
                         role, customer_id)
                    VALUES (?, ?, 'CUSTOMER', ?)
                    """,
                    request.username(),
                    hash,
                    customerId
                );

                return new RegistrationResponse(
                    customerId,
                    request.username()
                );
            });

        log.info("event=customer_registered");

        return registered;
    }


    public LoginResponse login(LoginRequest request) {

        var authenticated =
            authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken
                    .unauthenticated(
                        request.username(),
                        request.password()
                    )
            );

        var authorities = authenticated
            .getAuthorities()
            .stream()
            .map(GrantedAuthority::getAuthority)
            .toList();

        return new LoginResponse(
            authenticated.getName(),
            authorities
        );
    }


    public void changePassword(
            String username,
            ChangePasswordRequest request) {

        PasswordPolicy.validateNewPassword(
            request.newPassword()
        );

        // Capture the expected credential version
        // using its current encoded value.
        String previousHash = jdbc.query("""
            SELECT password_hash
            FROM app_users
            WHERE username = ?
            """,
            (rs, row) -> rs.getString("password_hash"),
            username
        ).stream()
         .findFirst()
         .orElseThrow(() ->
             new BadCredentialsException(
                 "Invalid credentials"
             )
         );

        authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken
                .unauthenticated(
                    username,
                    request.currentPassword()
                )
        );

        if (request.currentPassword().equals(
                request.newPassword())) {

            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Choose a different password"
            );
        }

        String replacementHash =
            encoder.encode(request.newPassword());

        // Atomic compare-and-set credential update.
        int updated = jdbc.update("""
            UPDATE app_users

            SET password_hash = ?,
                password_changed_at = CURRENT_TIMESTAMP,
                failed_attempts = 0,
                locked_until = NULL

            WHERE username = ?
              AND password_hash = ?
              AND enabled = TRUE
              AND (
                  locked_until IS NULL
                  OR locked_until <= statement_timestamp()
              )
            """,
            replacementHash,
            username,
            previousHash
        );

        if (updated != 1) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Credential state changed"
            );
        }

        log.info("event=password_changed");
    }
}
