package com.fintech.platform.security;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

class GuardedAuthenticationProviderTests {

    private final TrackingLoginAttempts attempts = new TrackingLoginAttempts();
    private final AtomicInteger userLookups = new AtomicInteger();
    private GuardedAuthenticationProvider provider;

    @BeforeEach
    void setUp() {
        var encoder = new BCryptPasswordEncoder(4);
        String passwordHash = encoder.encode("correct-password");
        var delegate = new DaoAuthenticationProvider(username -> {
            userLookups.incrementAndGet();
            if (username.equals("unknown")) {
                throw new UsernameNotFoundException("Invalid credentials");
            }
            return User.withUsername(username)
                    .password(passwordHash)
                    .roles("USER")
                    .disabled(username.equals("disabled"))
                    .build();
        });
        delegate.setPasswordEncoder(encoder);
        provider = new GuardedAuthenticationProvider(delegate, attempts);
    }

    @Test
    void authenticatesValidCredentialsAndClearsFailures() {
        var result = provider.authenticate(credentials("alice", "correct-password"));

        assertTrue(result.isAuthenticated());
        assertEquals("alice", result.getName());
        assertEquals("alice", attempts.successfulUsername);
        assertEquals(0, attempts.failures);
    }

    @Test
    void recordsBadPasswordWithoutRecordingSuccess() {
        assertThrows(BadCredentialsException.class,
                () -> provider.authenticate(credentials("alice", "wrong-password")));

        assertEquals(1, attempts.failures);
        assertEquals("alice", attempts.failedUsername);
        assertNull(attempts.successfulUsername);
    }

    @Test
    void rejectsUnknownUserAsBadCredentials() {
        assertThrows(BadCredentialsException.class,
                () -> provider.authenticate(credentials("unknown", "correct-password")));

        assertEquals(1, attempts.failures);
        assertNull(attempts.successfulUsername);
    }

    @Test
    void rejectsLockedAccountBeforeCheckingPassword() {
        attempts.locked = true;

        assertThrows(BadCredentialsException.class,
                () -> provider.authenticate(credentials("alice", "correct-password")));

        assertEquals("alice", attempts.checkedUsername);
        assertEquals(0, userLookups.get());
        assertEquals(0, attempts.failures);
        assertNull(attempts.successfulUsername);
    }

    @Test
    void rejectsAccountLockedOrDisabledDuringPasswordVerification() {
        attempts.acceptSuccess = false;

        assertThrows(BadCredentialsException.class,
                () -> provider.authenticate(credentials("alice", "correct-password")));

        assertEquals("alice", attempts.successfulUsername);
        assertEquals(0, attempts.failures);
    }

    @Test
    void preservesDisabledAccountRejectionWithoutCountingBadPassword() {
        assertThrows(DisabledException.class,
                () -> provider.authenticate(credentials("disabled", "correct-password")));

        assertEquals(0, attempts.failures);
        assertNull(attempts.successfulUsername);
    }

    @Test
    void supportsOnlyTokensSupportedByDelegate() {
        assertTrue(provider.supports(UsernamePasswordAuthenticationToken.class));
        assertFalse(provider.supports(TestingAuthenticationToken.class));
    }

    private UsernamePasswordAuthenticationToken credentials(String username, String password) {
        return UsernamePasswordAuthenticationToken.unauthenticated(username, password);
    }

    private static class TrackingLoginAttempts extends LoginAttempts {
        boolean locked;
        boolean acceptSuccess = true;
        int failures;
        String checkedUsername;
        String failedUsername;
        String successfulUsername;

        TrackingLoginAttempts() {
            super(new JdbcTemplate());
        }

        @Override
        public boolean isLocked(String username) {
            checkedUsername = username;
            return locked;
        }

        @Override
        public void failure(String username) {
            failures++;
            failedUsername = username;
        }

        @Override
        public boolean success(String username) {
            successfulUsername = username;
            return acceptSuccess;
        }
    }
}
