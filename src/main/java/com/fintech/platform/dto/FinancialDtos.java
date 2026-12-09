package com.fintech.platform.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

public final class FinancialDtos {
    private FinancialDtos() {
    }

    public record CreateCustomerRequest(
            @NotBlank @Size(max = 100) String name,

            @NotBlank @Email @Size(max = 255) String email) {
    }

    public record CreateAccountRequest(
            @NotNull @Positive Long customerId) {
    }

    public record CustomerResponse(
            Long id,
            String name,
            String email,
            Instant createdAt) {
    }

    public record AccountResponse(
            Long id,
            Long customerId,
            String currency,
            BigDecimal balance,
            String status,
            Instant createdAt) {
    }

    public record AccountDetailsResponse(

            Long id,
            Long customerId,
            String customerName,
            String currency,
            BigDecimal balance,
            String status

    ) {
    }
}