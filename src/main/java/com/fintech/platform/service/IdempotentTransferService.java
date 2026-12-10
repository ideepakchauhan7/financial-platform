
package com.fintech.platform.service;

import com.fintech.platform.dto.TransferDtos.*;
import com.fintech.platform.exception.TransferApiException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.access.prepost
    .PreAuthorize;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class IdempotentTransferService {

    private static final String OPERATION =
        "transfer:v1";

    private static final BigDecimal MAX_BALANCE =
        new BigDecimal("99999999999999999.99");

    private final JdbcTemplate jdbc;
    private final TransferService transfers;

    @PersistenceContext
    private EntityManager em;

    public IdempotentTransferService(
            JdbcTemplate jdbc,
            TransferService transfers) {

        this.jdbc = jdbc;
        this.transfers = transfers;
    }

    private record Claim(
        String requestHash,
        Long transferId
    ) {}

    private record AccountState(
        long id,
        long customerId,
        String status,
        String currency,
        BigDecimal balance
    ) {}


    @PreAuthorize("""
        hasRole('CUSTOMER')
        and authentication.name == #p0
        """)
    @Transactional(
        isolation = Isolation.READ_COMMITTED
    )
    public TransferResult execute(
            String username,
            UUID key,
            TransferRequest request) {

        BigDecimal amount = validate(request);

        if (key == null) {
            throw invalidRequest();
        }

        long sourceId = request.sourceAccountId();

        long destinationId =
            request.destinationAccountId();


        // 1. Resolve the authenticated local customer.
        long customerId = requireCustomer(username);

        // 2. Verify ownership even on replay.
        requireOwnership(customerId, sourceId);


        // 3. Calculate the normalized request hash.
        String fingerprint =
            TransferFingerprint.hash(
                sourceId,
                destinationId,
                amount
            );


        // 4. Atomically claim the request.
        int inserted = jdbc.update("""
            INSERT INTO transfer_idempotency (

                username,
                operation,
                idempotency_key,
                request_hash

            )

            VALUES (?, ?, ?, ?)

            ON CONFLICT (
                username,
                operation,
                idempotency_key
            )

            DO NOTHING
            """,

            username,
            OPERATION,
            key,
            fingerprint
        );


        // 5. Existing committed request.
        if (inserted == 0) {

            Claim existing = jdbc.queryForObject("""
                SELECT
                    request_hash,
                    transfer_id

                FROM transfer_idempotency

                WHERE username = ?
                  AND operation = ?
                  AND idempotency_key = ?
                """,

                (rs, row) -> new Claim(
                    rs.getString("request_hash"),
                    rs.getObject(
                        "transfer_id",
                        Long.class
                    )
                ),

                username,
                OPERATION,
                key
            );

            if (existing == null) {

                throw new IllegalStateException(
                    "Missing idempotency record"
                );
            }

            if (!existing.requestHash()
                         .equals(fingerprint)) {

                throw new TransferApiException(
                    HttpStatus.CONFLICT,

                    "IDEMPOTENCY_CONFLICT",

                    "The key was already used "
                    + "for a different request"
                );
            }

            if (existing.transferId() == null) {

                throw new IllegalStateException(
                    "Incomplete committed request"
                );
            }

            return new TransferResult(
                receipt(existing.transferId()),
                true
            );
        }


        // 6. Lock both accounts in deterministic order.
        // Recheck the authorization and business state.
        List<AccountState> locked = jdbc.query("""
            SELECT
                id,
                customer_id,
                status,
                currency,
                balance

            FROM accounts

            WHERE id IN (?, ?)

            ORDER BY id

            FOR UPDATE
            """,

            (rs, row) -> new AccountState(
                rs.getLong("id"),
                rs.getLong("customer_id"),
                rs.getString("status"),
                rs.getString("currency"),
                rs.getBigDecimal("balance")
            ),

            sourceId,
            destinationId
        );

        AccountState source = locked.stream()
            .filter(a -> a.id() == sourceId)
            .findFirst()
            .orElseThrow(this::forbidden);

        if (source.customerId() != customerId) {
            throw forbidden();
        }

        AccountState destination = locked.stream()
            .filter(a -> a.id() == destinationId)
            .findFirst()
            .orElseThrow(this::unavailableAccount);

        validateAccountState(
            source,
            destination,
            amount
        );


        // 7. Execute the existing JPA transfer engine.
        long transferId = transfers.transfer(
            sourceId,
            destinationId,
            amount
        );

        // Synchronize pending JPA writes with PostgreSQL.
        em.flush();


        // 8. Complete the idempotency record.
        int completed = jdbc.update("""
            UPDATE transfer_idempotency

            SET
                transfer_id = ?,
                completed_at = statement_timestamp()

            WHERE username = ?
              AND operation = ?
              AND idempotency_key = ?
              AND transfer_id IS NULL
            """,

            transferId,
            username,
            OPERATION,
            key
        );

        if (completed != 1) {

            throw new IllegalStateException(
                "Could not complete transfer receipt"
            );
        }


        // 9. Return database-persisted receipt values.
        return new TransferResult(
            receipt(transferId),
            false
        );
    }


    private long requireCustomer(String username) {

        return jdbc.query("""
            SELECT customer_id

            FROM app_users

            WHERE username = ?
              AND role = 'CUSTOMER'
              AND enabled = TRUE

              AND (
                  locked_until IS NULL
                  OR locked_until
                     <= statement_timestamp()
              )

            FOR SHARE
            """,

            (rs, row) ->
                rs.getLong("customer_id"),

            username

        ).stream()
         .findFirst()
         .orElseThrow(this::forbidden);
    }


    private void requireOwnership(
            long customerId,
            long accountId) {

        Boolean owned = jdbc.queryForObject("""
            SELECT EXISTS (

                SELECT 1

                FROM accounts

                WHERE id = ?
                  AND customer_id = ?
            )
            """,

            Boolean.class,
            accountId,
            customerId
        );

        if (!Boolean.TRUE.equals(owned)) {
            throw forbidden();
        }
    }


    private TransferReceipt receipt(long transferId) {

        return jdbc.queryForObject("""
            SELECT
                id,
                source_account_id,
                destination_account_id,
                amount,
                currency,
                occurred_at

            FROM transfers

            WHERE id = ?
            """,

            (rs, row) -> new TransferReceipt(
                rs.getLong("id"),

                rs.getLong("source_account_id"),

                rs.getLong("destination_account_id"),

                rs.getBigDecimal("amount"),

                rs.getString("currency"),

                rs.getObject(
                    "occurred_at",
                    OffsetDateTime.class
                )
            ),

            transferId
        );
    }


    private BigDecimal validate(
            TransferRequest request) {

        if (request == null
            || request.sourceAccountId() == null
            || request.destinationAccountId() == null
            || request.amount() == null
            || request.sourceAccountId() <= 0
            || request.destinationAccountId() <= 0
            || request.sourceAccountId().equals(
                request.destinationAccountId())
            || request.amount().signum() <= 0
            || request.amount().scale() > 2
            || request.amount().compareTo(
                MAX_BALANCE) > 0) {

            throw invalidRequest();
        }

        return request.amount().setScale(
            2,
            RoundingMode.UNNECESSARY
        );
    }


    private void validateAccountState(
            AccountState source,
            AccountState destination,
            BigDecimal amount) {

        if (!"ACTIVE".equals(source.status())
            || !"ACTIVE".equals(destination.status())
            || !"INR".equals(source.currency())
            || !"INR".equals(destination.currency())) {

            throw unavailableAccount();
        }

        if (source.balance().compareTo(amount) < 0) {

            throw new TransferApiException(
                HttpStatus.CONFLICT,

                "INSUFFICIENT_FUNDS",

                "Insufficient available balance"
            );
        }

        if (destination.balance()
                .add(amount)
                .compareTo(MAX_BALANCE) > 0) {

            throw unavailableAccount();
        }
    }


    private TransferApiException invalidRequest() {

        return new TransferApiException(
            HttpStatus.BAD_REQUEST,

            "INVALID_TRANSFER_REQUEST",

            "Invalid transfer parameters"
        );
    }


    private TransferApiException forbidden() {

        return new TransferApiException(
            HttpStatus.FORBIDDEN,

            "ACCESS_DENIED",

            "Transfer is not permitted"
        );
    }


    private TransferApiException unavailableAccount() {

        return new TransferApiException(
            HttpStatus.CONFLICT,

            "ACCOUNT_UNAVAILABLE",

            "Transfer accounts are unavailable"
        );
    }
}
