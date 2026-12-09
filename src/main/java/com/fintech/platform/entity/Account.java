package com.fintech.platform.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import com.fintech.platform.exception.InsufficientFundsException;

@Entity
@Table(name = "accounts")
public class Account {
    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY,optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private Customer customer;

    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AccountStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected Account() {
    }

    public Account(Customer customer) {
        this.customer = Objects.requireNonNull(customer);
        this.currency = "INR";
        this.balance = new BigDecimal("0.00");
        this.status = AccountStatus.ACTIVE;
        this.createdAt = Instant.now();
    }
    public void debit(BigDecimal amount) {

        requireActive();

        BigDecimal value = positiveAmount(amount);

        if (balance.compareTo(value) < 0) {
            throw new InsufficientFundsException();
        }

        balance = balance.subtract(value);
    }
    public void credit(BigDecimal amount) {

        requireActive();

        BigDecimal value = positiveAmount(amount);

        BigDecimal next = balance.add(value);

        if (next.compareTo(MAX_BALANCE) > 0) {
            throw new IllegalStateException(
                "Account balance limit exceeded"
            );
        }

        balance = next;
    }
    public static BigDecimal positiveAmount(
            BigDecimal amount) {

        if (amount == null || amount.signum() <= 0) {

            throw new IllegalArgumentException(
                "Transfer amount must be positive"
            );
        }

        BigDecimal normalized = amount.setScale(
            2, RoundingMode.UNNECESSARY
        );

        if (normalized.compareTo(MAX_BALANCE) > 0) {

            throw new IllegalArgumentException(
                "Transfer amount exceeds supported limit"
            );
        }

        return normalized;
    }
    private void requireActive() {

        if (status != AccountStatus.ACTIVE) {

            throw new IllegalStateException(
                "Account is not active"
            );
        }
    }

    public Long getId() {
        return id;
    }
    public Customer getCustomer(){
        return customer;
    }

    public Long getCustomerId() {
        return customer.getId();
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
    public Long getVersion() {
        return version;
    }

}