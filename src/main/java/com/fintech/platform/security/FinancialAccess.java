package com.fintech.platform.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component("financialAccess")
public class FinancialAccess {
    private final JdbcTemplate jdbc;

    public FinancialAccess(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }
    // Verify ownership of a customer record

    public boolean ownsCustomer(Authentication authentication, long customerId) {
        if (authentication == null || customerId <= 0) {
            return false;
        }
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                SELECT 1
                FROM app_users u
                WHERE u.username = ?
                AND u.customer_id=?
                AND u.role = 'CUSTOMER'
                AND u.enabled = TRUE)""", Boolean.class, authentication.getName(), customerId));

    }

    // Verify ownership of an account record
    public boolean ownsAccount(Authentication authentication,long accountId){
        if(authentication==null || accountId<=0){
            return false;
        }
        return Boolean.TRUE.equals(
            jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM app_users u

                    JOIN accounts a
                        ON a.customer_id = u.customer_id

                    WHERE u.username = ?
                      AND a.id = ?
                      AND u.role = 'CUSTOMER'
                      AND u.enabled = TRUE
                )
                """,

                Boolean.class,
                authentication.getName(),
                accountId
            )
        );
    }
}
