
package com.fintech.platform.service;

import com.fintech.platform.dto.IdentityDtos.LoginRequest;
import com.fintech.platform.dto.TokenDtos.TokenResponse;

import com.fintech.platform.security.JwtConfig;
import com.fintech.platform.security.RefreshTokens;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.authentication.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional(propagation = Propagation.NEVER)
public class TokenService {

    private static final Logger log =
        LoggerFactory.getLogger(TokenService.class);

    private final JdbcTemplate jdbc;
    private final JwtEncoder encoder;
    private final AuthenticationManager authentication;
    private final TransactionTemplate transactions;

    public TokenService(
            JdbcTemplate jdbc,
            JwtEncoder encoder,
            AuthenticationManager authentication,
            TransactionTemplate transactions) {

        this.jdbc = jdbc;
        this.encoder = encoder;
        this.authentication = authentication;
        this.transactions = transactions;
    }


    private record UserState(
        String username,
        String role,
        String passwordHash,
        boolean eligible
    ) {}

    private record RefreshState(
        UUID sessionId,
        boolean used,
        boolean active
    ) {}


    // 1. Authenticate and create a new session.
    public TokenResponse login(LoginRequest request) {

        // Observe the credential state before authentication.
        String expectedHash = jdbc.query("""
            SELECT password_hash
            FROM app_users
            WHERE username = ?
            """,
            (rs, row) -> rs.getString("password_hash"),
            request.username()
        ).stream()
         .findFirst()
         .orElse(null);

        // Reuse Day 67's guarded authentication pipeline.
        // Expensive password verification occurs outside
        // the session-creation transaction.
        authentication.authenticate(
            UsernamePasswordAuthenticationToken
                .unauthenticated(
                    request.username(),
                    request.password()
                )
        );

        TokenResponse result =
            transactions.execute(status -> {

                UserState user =
                    lockUser(request.username());

                // Reject credential changes that raced
                // with the password verification.
                if (user == null
                    || !user.eligible()
                    || expectedHash == null
                    || !Objects.equals(
                        expectedHash,
                        user.passwordHash()
                    )) {

                    return null;
                }

                UUID sessionId = UUID.randomUUID();

                jdbc.update("""
                    INSERT INTO auth_sessions
                        (id, username, expires_at)

                    VALUES (
                        ?, ?,
                        statement_timestamp()
                            + INTERVAL '7 days'
                    )
                    """,
                    sessionId,
                    user.username()
                );

                return issuePair(user, sessionId);
            });

        return requireResult(result);
    }


    // 2. Rotate a refresh token atomically.
    public TokenResponse refresh(String raw) {

        if (!RefreshTokens.validFormat(raw)) {
            throw invalidCredentials();
        }

        String digest = RefreshTokens.hash(raw);

        TokenResponse result =
            transactions.execute(status -> {

                // Discover the owner of this token.
                String username = jdbc.query("""
                    SELECT s.username
                    FROM refresh_tokens t

                    JOIN auth_sessions s
                      ON s.id = t.session_id

                    WHERE t.token_hash = ?
                    """,
                    (rs, row) -> rs.getString("username"),
                    digest
                ).stream()
                 .findFirst()
                 .orElse(null);

                if (username == null) {
                    return null;
                }

                // Serialize token operations for this user.
                UserState user = lockUser(username);

                if (user == null) {
                    return null;
                }

                // Reload token state AFTER acquiring the lock.
                RefreshState token = jdbc.query("""
                    SELECT
                        s.id,

                        t.used_at IS NOT NULL AS used,

                        (
                            s.revoked_at IS NULL
                            AND s.expires_at
                                > statement_timestamp()
                        ) AS active

                    FROM refresh_tokens t

                    JOIN auth_sessions s
                      ON s.id = t.session_id

                    WHERE t.token_hash = ?
                      AND s.username = ?
                    """,

                    (rs, row) -> new RefreshState(
                        rs.getObject("id", UUID.class),
                        rs.getBoolean("used"),
                        rs.getBoolean("active")
                    ),

                    digest,
                    username
                ).stream()
                 .findFirst()
                 .orElse(null);

                if (token == null || !token.active()) {
                    return null;
                }

                // Replay of an already-consumed token.
                if (token.used()) {

                    revokeSession(
                        token.sessionId(),
                        username
                    );

                    log.warn("event=refresh_token_reuse");

                    // Return normally so revocation COMMITS.
                    return null;
                }

                if (!user.eligible()) {
                    return null;
                }

                int changed = jdbc.update("""
                    UPDATE refresh_tokens
                    SET used_at = statement_timestamp()

                    WHERE token_hash = ?
                      AND used_at IS NULL
                    """,
                    digest
                );

                if (changed != 1) {

                    throw new IllegalStateException(
                        "Refresh state changed unexpectedly"
                    );
                }

                return issuePair(
                    user,
                    token.sessionId()
                );
            });

        // Throw authentication failure only AFTER
        // the transaction has completed.
        return requireResult(result);
    }


    // 3. Revoke the authenticated user's session.
    public void logout(
            String username,
            UUID sessionId) {

        transactions.executeWithoutResult(status -> {

            if (lockUser(username) != null) {

                revokeSession(sessionId, username);
            }
        });
    }


    private UserState lockUser(String username) {

        return jdbc.query("""
            SELECT

                username,

                role,

                password_hash,

                (
                    enabled = TRUE

                    AND (
                        locked_until IS NULL
                        OR locked_until
                           <= statement_timestamp()
                    )
                ) AS eligible

            FROM app_users

            WHERE username = ?

            FOR UPDATE
            """,

            (rs, row) -> new UserState(
                rs.getString("username"),
                rs.getString("role"),
                rs.getString("password_hash"),
                rs.getBoolean("eligible")
            ),

            username
        ).stream()
         .findFirst()
         .orElse(null);
    }


    private TokenResponse issuePair(
            UserState user,
            UUID sessionId) {

        String refresh = RefreshTokens.generate();

        jdbc.update("""
            INSERT INTO refresh_tokens
                (token_hash, session_id)
            VALUES (?, ?)
            """,
            RefreshTokens.hash(refresh),
            sessionId
        );

        Instant now = Instant.now();

        JwtClaimsSet claims =
            JwtClaimsSet.builder()

                .issuer(JwtConfig.ISSUER)

                .subject(user.username())

                .audience(
                    List.of(JwtConfig.AUDIENCE)
                )

                .issuedAt(now)

                .notBefore(now)

                .expiresAt(
                    now.plusSeconds(
                        JwtConfig.ACCESS_SECONDS
                    )
                )

                .id(UUID.randomUUID().toString())

                .claim(
                    "roles",
                    List.of(user.role())
                )

                .claim(
                    "sid",
                    sessionId.toString()
                )

                .claim("token_use", "access")

                .build();

        JwsHeader header =
            JwsHeader.with(SignatureAlgorithm.RS256)
                .type("JWT")
                .build();

        String access = encoder.encode(
            JwtEncoderParameters.from(
                header,
                claims
            )
        ).getTokenValue();

        return new TokenResponse(
            access,
            refresh,
            "Bearer",
            JwtConfig.ACCESS_SECONDS
        );
    }


    private void revokeSession(
            UUID sessionId,
            String username) {

        jdbc.update("""
            UPDATE auth_sessions

            SET revoked_at = statement_timestamp()

            WHERE id = ?
              AND username = ?
              AND revoked_at IS NULL
            """,
            sessionId,
            username
        );
    }


    private TokenResponse requireResult(
            TokenResponse result) {

        if (result == null) {
            throw invalidCredentials();
        }

        return result;
    }


    private BadCredentialsException invalidCredentials() {

        return new BadCredentialsException(
            "Invalid credentials"
        );
    }
}
