
package com.fintech.platform.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class LoginAttempts {

    private final JdbcTemplate jdbc;

    public LoginAttempts(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isLocked(String username) {

        return Boolean.TRUE.equals(
            jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM app_users
                    WHERE username = ?
                      AND locked_until > statement_timestamp()
                )
                """,
                Boolean.class,
                username
            )
        );
    }


    @Transactional(
        propagation = Propagation.REQUIRES_NEW
    )
    public void failure(String username) {

        jdbc.update("""
            UPDATE app_users

            SET failed_attempts = CASE
                    WHEN locked_until IS NOT NULL
                        THEN 1
                    ELSE failed_attempts + 1
                END,

                locked_until = CASE
                    WHEN locked_until IS NULL
                         AND failed_attempts >= 4
                        THEN statement_timestamp()
                             + INTERVAL '5 minutes'
                    ELSE NULL
                END

            WHERE username = ?
              AND enabled = TRUE
              AND (
                  locked_until IS NULL
                  OR locked_until <= statement_timestamp()
              )
            """,
            username
        );
    }


    @Transactional(
        propagation = Propagation.REQUIRES_NEW
    )
    public boolean success(String username) {

        int updated = jdbc.update("""
            UPDATE app_users

            SET failed_attempts = 0,
                locked_until = NULL

            WHERE username = ?
              AND enabled = TRUE
              AND (
                  locked_until IS NULL
                  OR locked_until <= statement_timestamp()
              )
            """,
            username
        );

        return updated == 1;
    }
}
