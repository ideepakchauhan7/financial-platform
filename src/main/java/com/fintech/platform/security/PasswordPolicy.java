package com.fintech.platform.security;

import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class PasswordPolicy {
    private PasswordPolicy() {
    }

    public static boolean acceptableInput(String password) {
        return password != null && !password.isEmpty()
                && password.length() <= 72
                && password.getBytes(
                        StandardCharsets.UTF_8).length <= 72;
    }

    public static void validateNewPassword(String password) {
        if (!acceptableInput(password)
                || password.codePointCount(
                        0, password.length()) < 15
                || password.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password does not satisfy policy");
        }
    }
}
