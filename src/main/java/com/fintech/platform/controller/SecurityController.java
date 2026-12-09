
package com.fintech.platform.controller;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class SecurityController {

    public record CsrfResponse(
        String headerName,
        String token
    ) {}

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken csrfToken) {

        return new CsrfResponse(
            csrfToken.getHeaderName(),
            csrfToken.getToken()
        );
    }
}
