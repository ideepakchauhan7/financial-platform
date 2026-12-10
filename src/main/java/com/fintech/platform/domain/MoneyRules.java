
package com.fintech.platform.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyRules {

    // PostgreSQL NUMERIC(19,2)
    public static final BigDecimal MAX =
        new BigDecimal("99999999999999999.99");

    private MoneyRules() {}


    public enum Reason {

        INVALID_AMOUNT,

        INVALID_BALANCE,

        INSUFFICIENT_FUNDS,

        BALANCE_LIMIT
    }


    public static final class Violation
            extends IllegalArgumentException {

        private final Reason reason;

        public Violation(Reason reason) {

            super(reason.name());

            this.reason = reason;
        }

        public Reason reason() {

            return reason;
        }
    }


    public static BigDecimal normalizeAmount(
            BigDecimal amount) {

        if (amount == null
            || amount.signum() <= 0
            || amount.scale() > 2
            || amount.compareTo(MAX) > 0) {

            throw new Violation(
                Reason.INVALID_AMOUNT
            );
        }

        return amount.setScale(
            2,
            RoundingMode.UNNECESSARY
        );
    }


    private static BigDecimal normalizeBalance(
            BigDecimal balance) {

        if (balance == null
            || balance.signum() < 0
            || balance.scale() > 2
            || balance.compareTo(MAX) > 0) {

            throw new Violation(
                Reason.INVALID_BALANCE
            );
        }

        return balance.setScale(
            2,
            RoundingMode.UNNECESSARY
        );
    }


    public static BigDecimal debit(
            BigDecimal balance,
            BigDecimal amount) {

        BigDecimal current =
            normalizeBalance(balance);

        BigDecimal value =
            normalizeAmount(amount);

        if (current.compareTo(value) < 0) {

            throw new Violation(
                Reason.INSUFFICIENT_FUNDS
            );
        }

        return current.subtract(value);
    }


    public static BigDecimal credit(
            BigDecimal balance,
            BigDecimal amount) {

        BigDecimal current =
            normalizeBalance(balance);

        BigDecimal value =
            normalizeAmount(amount);

        BigDecimal result =
            current.add(value);

        if (result.compareTo(MAX) > 0) {

            throw new Violation(
                Reason.BALANCE_LIMIT
            );
        }

        return result;
    }
}
