
package com.fintech.platform.security;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.crypto.password
    .PasswordEncoder;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support
    .TransactionTemplate;

import java.nio.charset.StandardCharsets;

@Component
@Profile("security-lab")
public class SecurityLabData implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transactions;

    public SecurityLabData(
            JdbcTemplate jdbc,
            PasswordEncoder encoder,
            TransactionTemplate transactions) {

        this.jdbc = jdbc;
        this.encoder = encoder;
        this.transactions = transactions;
    }

    @Override
    public void run(ApplicationArguments args) {

        transactions.executeWithoutResult(status -> {

            provisionCustomer(
                "rahul",
                "Rahul Lab",
                "rahul.security@example.invalid",
                "LAB_RAHUL_PASSWORD"
            );

            provisionCustomer(
                "priya",
                "Priya Lab",
                "priya.security@example.invalid",
                "LAB_PRIYA_PASSWORD"
            );

            if (!exists("finance-admin")) {

                jdbc.update("""
                    INSERT INTO app_users
                        (username, password_hash, role)
                    VALUES (?, ?, 'ADMIN')
                    """,

                    "finance-admin",
                    passwordHash("LAB_ADMIN_PASSWORD")
                );
            }
        });
    }

    private void provisionCustomer(
            String username,
            String name,
            String email,
            String passwordVariable) {

        if (exists(username)) {
            return;
        }

        jdbc.update("""
            INSERT INTO customers
                (name, email, created_at)
            VALUES (?, ?, CURRENT_TIMESTAMP)
            ON CONFLICT (email) DO NOTHING
            """, name, email
        );

        Long customerId = jdbc.queryForObject(
            "SELECT id FROM customers WHERE email = ?",
            Long.class,
            email
        );

        jdbc.update("""
            INSERT INTO app_users
                (username, password_hash, role, customer_id)
            VALUES (?, ?, 'CUSTOMER', ?)
            """,

            username,
            passwordHash(passwordVariable),
            customerId
        );
    }

    private boolean exists(String username) {

        return Boolean.TRUE.equals(
            jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM app_users
                    WHERE username = ?
                )
                """,
                Boolean.class,
                username
            )
        );
    }

    private String passwordHash(String variable) {

        String password = System.getenv(variable);

        if (password == null ||
            password.length() < 16 ||
            password.getBytes(
                StandardCharsets.UTF_8
            ).length > 72) {

            throw new IllegalStateException(
                "Configure a suitable lab password: "
                    + variable
            );
        }

        return encoder.encode(password);
    }
}
