
package com.fintech.platform.controller;

import com.fintech.platform.dto.TransferDtos.*;
import com.fintech.platform.exception.TransferApiException;
import com.fintech.platform.service.IdempotentTransferService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.*;
import org.springframework.http.converter
    .HttpMessageNotReadableException;

import org.springframework.security.access.prepost
    .PreAuthorize;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transfers")
@Tag(
    name = "Financial Transfers",
    description = "Authorized simulated financial transfers"
)
public class TransferController {

    private final IdempotentTransferService service;

    public TransferController(
            IdempotentTransferService service) {

        this.service = service;
    }


    @Operation(
        operationId = "createTransferV1",

        summary = "Execute an idempotent transfer",

        description = """
            Transfer INR between accounts.

            The caller must own the source account.

            Repeating a successful request with the
            same key returns its original receipt.

            A different request using a previously
            committed key returns HTTP 409.
            """,

        security = @SecurityRequirement(
            name = "bearerAuth"
        )
    )

    @ApiResponses({

        @ApiResponse(
            responseCode = "200",

            description = "Transfer completed or replayed",

            headers = @Header(
                name = "Idempotency-Replayed",
                description = "True for a replay",
                schema = @Schema(type = "boolean")
            ),

            content = @Content(
                schema = @Schema(
                    implementation = TransferReceipt.class
                )
            )
        ),

        @ApiResponse(
            responseCode = "400",

            description = "Invalid request",

            content = @Content(
                schema = @Schema(
                    implementation = ApiProblem.class
                )
            )
        ),

        @ApiResponse(
            responseCode = "401",
            description = "Invalid or missing authentication"
        ),

        @ApiResponse(
            responseCode = "403",
            description = "Transfer not authorized"
        ),

        @ApiResponse(
            responseCode = "409",

            description = """
                Idempotency conflict,
                insufficient funds,
                or unavailable account
                """,

            content = @Content(
                schema = @Schema(
                    implementation = ApiProblem.class
                )
            )
        )
    })

    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping(
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<TransferReceipt> transfer(

            @Parameter(hidden = true)
            Authentication authentication,

            @Parameter(
                description = """
                    Unique UUID for an intended transfer.
                    Reuse this key when retrying it.
                    """,
                required = true,
                schema = @Schema(
                    type = "string",
                    format = "uuid"
                )
            )
            @RequestHeader("Idempotency-Key")
            String rawKey,

            @Valid @RequestBody
            TransferRequest request) {

        UUID key = parseKey(rawKey);

        TransferResult result = service.execute(
            authentication.getName(),
            key,
            request
        );

        return ResponseEntity.ok()

            .cacheControl(CacheControl.noStore())

            .header(
                "Idempotency-Replayed",
                Boolean.toString(result.replayed())
            )

            .body(result.receipt());
    }


    private UUID parseKey(String raw) {

        if (raw == null || !raw.matches(
            "(?i)[0-9a-f]{8}-[0-9a-f]{4}-"
            + "[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
        )) {

            throw new TransferApiException(
                HttpStatus.BAD_REQUEST,

                "INVALID_IDEMPOTENCY_KEY",

                "Idempotency-Key must be a UUID"
            );
        }

        return UUID.fromString(raw);
    }


    @ExceptionHandler(TransferApiException.class)
    public ResponseEntity<ApiProblem> transferError(
            TransferApiException ex) {

        return ResponseEntity
            .status(ex.getStatus())

            .cacheControl(CacheControl.noStore())

            .body(new ApiProblem(
                ex.getCode(),
                ex.getMessage()
            ));
    }


    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        MissingRequestHeaderException.class,
        HttpMessageNotReadableException.class
    })
    public ResponseEntity<ApiProblem> invalidInput() {

        return ResponseEntity.badRequest()

            .cacheControl(CacheControl.noStore())

            .body(new ApiProblem(
                "INVALID_TRANSFER_REQUEST",
                "Invalid transfer request or header"
            ));
    }
}
