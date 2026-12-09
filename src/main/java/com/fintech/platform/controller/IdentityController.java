
package com.fintech.platform.controller;

import com.fintech.platform.dto.IdentityDtos.*;
import com.fintech.platform.dto.TokenDtos.*;

import com.fintech.platform.service.IdentityService;
import com.fintech.platform.service.TokenService;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

import org.springframework.security.authentication
    .AuthenticationServiceException;

import org.springframework.security.core.AuthenticationException;

import org.springframework.security.core.annotation
    .AuthenticationPrincipal;

import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class IdentityController {

    private final IdentityService identities;
    private final TokenService tokens;

    public IdentityController(
            IdentityService identities,
            TokenService tokens) {

        this.identities = identities;
        this.tokens = tokens;
    }


    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(

            @Valid @RequestBody RegisterRequest request) {

        var registered =
            identities.register(request);

        return ResponseEntity.created(
            URI.create(
                "/api/customers/"
                    + registered.customerId()
            )
        ).body(registered);
    }


    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(

            @Valid @RequestBody LoginRequest request) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(tokens.login(request));
    }


    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(

            @Valid @RequestBody RefreshRequest request) {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                tokens.refresh(request.refreshToken())
            );
    }


    @PostMapping("/logout")
    public ResponseEntity<Void> logout(

            @AuthenticationPrincipal Jwt jwt) {

        tokens.logout(

            jwt.getSubject(),

            UUID.fromString(
                jwt.getClaimAsString("sid")
            )
        );

        return ResponseEntity.noContent().build();
    }


    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(

            @AuthenticationPrincipal Jwt jwt,

            @Valid @RequestBody
            ChangePasswordRequest request) {

        identities.changePassword(
            jwt.getSubject(),
            request
        );

        return ResponseEntity.noContent().build();
    }


    @ExceptionHandler(
        AuthenticationServiceException.class
    )
    public ResponseEntity<Map<String, String>>
            unavailable() {

        return ResponseEntity.status(503)

            .cacheControl(CacheControl.noStore())

            .body(Map.of(
                "code", "AUTHENTICATION_UNAVAILABLE",
                "message", "Authentication unavailable"
            ));
    }


    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, String>>
            invalidCredentials() {

        return ResponseEntity.status(401)

            .header(
                "WWW-Authenticate",
                "Bearer realm=\"Financial Platform\""
            )

            .cacheControl(CacheControl.noStore())

            .body(Map.of(
                "code", "UNAUTHENTICATED",
                "message", "Invalid credentials or token"
            ));
    }
}
