package com.fintech.platform.security;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;

public final class GuardedAuthenticationProvider
        implements AuthenticationProvider {

    private final DaoAuthenticationProvider delegate;
    private final LoginAttempts attempts;

    public GuardedAuthenticationProvider(
            DaoAuthenticationProvider delegate,
            LoginAttempts attempts) {
        this.delegate = delegate;
        this.attempts = attempts;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        String username = authentication.getName();

        if (attempts.isLocked(username)) {
            throw new BadCredentialsException("Invalid username or password");
        }

        Authentication result;
        try {
            result = delegate.authenticate(authentication);
        } catch (BadCredentialsException ex) {
            attempts.failure(username);
            throw ex;
        }

        if (result == null) {
            return null;
        }

        if (!attempts.success(username)) {
            throw new BadCredentialsException("Invalid username or password");
        }

        return result;
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return delegate.supports(authentication);
    }
}