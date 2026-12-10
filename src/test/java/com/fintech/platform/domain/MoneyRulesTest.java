package com.fintech.platform.domain;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class MoneyRulesTest {
    @Test
    void shouldRejectOverspending(){
        assertThrows(IllegalArgumentException.class,()-> MoneyRules.debit(new BigDecimal("100.00"),new BigDecimal("150.00")));

    }
}
