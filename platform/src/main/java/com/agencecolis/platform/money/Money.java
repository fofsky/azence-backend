package com.agencecolis.platform.money;

public record Money(long amountCents, String currency) {

    public Money {
        if (amountCents < 0) {
            throw new IllegalArgumentException("amountCents must be zero or positive");
        }
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("currency is required");
        }
    }

    public static Money usd(long amountCents) {
        return new Money(amountCents, "USD");
    }

    public Money plus(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("currency mismatch");
        }
        return new Money(Math.addExact(amountCents, other.amountCents), currency);
    }
}
