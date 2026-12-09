package com.fintech.platform.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "transfers")
public class Transfer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_account_id", nullable = false, updatable = false)
    private Long sourceAccountId;

    @Column(name = "destination_account_id", nullable = false, updatable = false)
    private Long destinationAccountId;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected Transfer() {
    }

    public Transfer(
            long sourceAccountId,
            long destinationAccountId,
            BigDecimal amount) {

        if (sourceAccountId <= 0 ||
                destinationAccountId <= 0 ||
                sourceAccountId == destinationAccountId) {

            throw new IllegalArgumentException(
                    "Invalid transfer accounts");
        }

        this.sourceAccountId = sourceAccountId;

        this.destinationAccountId = destinationAccountId;

        this.amount = Account.positiveAmount(amount);

        this.currency = "INR";

        this.occurredAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getSourceAccountId() {
        return sourceAccountId;
    }

    public Long getDestinationAccountId() {
        return destinationAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}