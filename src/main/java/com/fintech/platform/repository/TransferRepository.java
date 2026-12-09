package com.fintech.platform.repository;

import com.fintech.platform.dto.TransferSummary;
import com.fintech.platform.entity.Transfer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
        String PROJECTION = """
                        select new com.fintech.platform.dto.TransferSummary(
                        t.id,
                        t.sourceAccountId,
                        t.destinationAccountId,
                        t.amount,
                        t.currency,
                        t.occurredAt
                        )
                        from Transfer t
                        """;

        String ACCOUNT_FILTER = """
                        where (
                        t.sourceAccountId= :accountId
                        or t.destinationAccountId = :accountId
                        )
                        """;
        // Offset pagination with totalcount

        @Query(value = PROJECTION + ACCOUNT_FILTER
                        + " order by t.id desc", countQuery = "select count(t) from Transfer t " + ACCOUNT_FILTER)
        Page<TransferSummary> findHistory(@Param("accountId") long accountId, Pageable pageable);
        // Slice without total count

        @Query(PROJECTION + ACCOUNT_FILTER + "order by t.id desc")
        Slice<TransferSummary> findHistorySlice(
                        @Param("accountId") long accountId, Pageable pageable);

        // Keyset pagination
        @Query(PROJECTION + ACCOUNT_FILTER + """
                        and t.id < :beforeId
                        order by t.id desc
                        """)
        List<TransferSummary> findBefore(@Param("accountId") long accountId, @Param("beforeId") long beforeId,
                        Pageable pageable);

        // Native SQL reporting projection
        interface MonthlyOutgoing {
                Integer getMonth();

                Long getTransferCount();

                BigDecimal getTotalAmount();
        }

        @Query(value = """
                        SELECT
                            CAST(
                                EXTRACT(
                                    MONTH FROM
                                    occurred_at AT TIME ZONE 'UTC'
                                ) AS INTEGER
                            ) AS "month",

                            COUNT(*) AS "transferCount",

                            SUM(amount) AS "totalAmount"

                        FROM transfers

                        WHERE source_account_id = :accountId
                          AND occurred_at >= :startTime
                          AND occurred_at < :endTime

                        GROUP BY 1
                        ORDER BY 1
                        """, nativeQuery = true)
        List<MonthlyOutgoing> findMonthlyOutgoing(
                        @Param("accountId") long accountId,
                        @Param("startTime") Instant startTime,
                        @Param("endTime") Instant endTime);

}
