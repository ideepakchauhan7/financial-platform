
package com.fintech.platform.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public final class IdentityDtos {

    private IdentityDtos() {}


    public record RegisterRequest(

        @NotBlank
        @Size(max = 100)
        String name,

        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotNull
        @Pattern(
            regexp = "[a-z0-9][a-z0-9._-]{2,99}"
        )
        String username,

        @NotNull
        @Size(min = 15, max = 72)
        String password

    ) {

        @Override
        public String toString() {
            return "RegisterRequest[REDACTED]";
        }
    }


    public record LoginRequest(

        @NotBlank
        @Size(max = 100)
        String username,

        @NotNull
        @Size(min = 1, max = 72)
        String password

    ) {

        @Override
        public String toString() {
            return "LoginRequest[REDACTED]";
        }
    }


    public record ChangePasswordRequest(

        @NotNull
        @Size(min = 1, max = 72)
        String currentPassword,

        @NotNull
        @Size(min = 15, max = 72)
        String newPassword

    ) {

        @Override
        public String toString() {
            return "ChangePasswordRequest[REDACTED]";
        }
    }


    public record RegistrationResponse(
        Long customerId,
        String username
    ) {}


    public record LoginResponse(
        String username,
        List<String> authorities
    ) {}
}
