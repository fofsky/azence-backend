package com.agencecolis.platform.money;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneyTest {

    @Test
    void addsCentsInTheSameCurrency() {
        Money total = Money.usd(850).plus(Money.usd(1700));
        assertEquals(2550, total.amountCents());
        assertEquals("USD", total.currency());
    }

    @Test
    void rejectsANegativeAmount() {
        assertThrows(IllegalArgumentException.class, () -> Money.usd(-1));
    }
}
