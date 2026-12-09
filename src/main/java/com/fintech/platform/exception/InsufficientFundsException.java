package com.fintech.platform.exception;

public class InsufficientFundsException
        extends RuntimeException {

    public InsufficientFundsException() {

        super("Insufficient account balance");
    }
}