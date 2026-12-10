
package com.fintech.platform.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class TransferFingerprint {

    private TransferFingerprint() {}

    public static String hash(
            long sourceId,
            long destinationId,
            BigDecimal amount) {

        BigDecimal normalized = amount.setScale(
            2,
            RoundingMode.UNNECESSARY
        );

        String canonical =
            "transfer:v1|"
            + sourceId + "|"
            + destinationId + "|"
            + normalized.toPlainString()
            + "|INR";

        try {

            byte[] digest =
                MessageDigest.getInstance("SHA-256")
                    .digest(
                        canonical.getBytes(
                            StandardCharsets.UTF_8
                        )
                    );

            return HexFormat.of().formatHex(digest);

        } catch (NoSuchAlgorithmException ex) {

            throw new IllegalStateException(
                "SHA-256 unavailable",
                ex
            );
        }
    }
}
