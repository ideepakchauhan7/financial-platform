
package com.fintech.platform.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class TransferDtos {

    private TransferDtos() {}

    public record TransferRequest(

        @NotNull
        @Positive
        Long sourceAccountId,

        @NotNull
        @Positive
        Long destinationAccountId,

        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 17, fraction = 2)
        BigDecimal amount

    ) {}

    public record TransferReceipt(

        long transferId,

        long sourceAccountId,

        long destinationAccountId,

        BigDecimal amount,

        String currency,

        OffsetDateTime occurredAt

    ) {}

    public record TransferResult(

        TransferReceipt receipt,

        boolean replayed

    ) {}

    public record ApiProblem(
        String code,
        String message
    ) {}
}
