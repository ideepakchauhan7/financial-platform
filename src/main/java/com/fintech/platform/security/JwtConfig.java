
package com.fintech.platform.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

public final class RefreshTokens {

    private static final SecureRandom RANDOM =
        new SecureRandom();

    private RefreshTokens() {}

    public static String generate() {

        byte[] bytes = new byte[32];

        RANDOM.nextBytes(bytes);

        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(bytes);
    }

    public static boolean validFormat(String raw) {

        return raw != null
            && raw.length() == 43
            && raw.matches("[A-Za-z0-9_-]{43}");
    }

    public static String hash(String raw) {

        try {

            byte[] digest =
                MessageDigest.getInstance("SHA-256")
                    .digest(
                        raw.getBytes(
                            StandardCharsets.US_ASCII
                        )
                    );

            return HexFormat.of().formatHex(digest);

        } catch (NoSuchAlgorithmException ex) {

            throw new IllegalStateException(
                "SHA-256 unavailable", ex
            );
        }
    }
}
