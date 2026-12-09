package com.fintech.platform.dto;
import java.math.BigDecimal;
import java.time.Instant;

public record TransferSummary (
    Long id,
    Long sourceAccountId,
    Long destinationAccountId,
    BigDecimal amount,
    String currency,
    Instant occurredAt
){}
