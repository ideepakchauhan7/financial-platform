package com.fintech.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class TokenDtos {

    private TokenDtos() {}

    public record TokenResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn
    ) {

        @Override
        public String toString() {
            return "TokenResponse[REDACTED]";
        }
    }

    public record RefreshRequest(

        @NotBlank
        @Size(min = 43, max = 43)
        String refreshToken

    ) {

        @Override
        public String toString() {
            return "RefreshRequest[REDACTED]";
        }
    }
}