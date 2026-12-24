package com.dto;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TransactionTypeTest {

    @Test
    void moneyInDefaultsToIncome() {
        assertEquals(TransactionType.INCOME, TransactionType.defaultFor(new BigDecimal("2000"), "Counter Credit"));
    }

    @Test
    void moneyOutDefaultsToSpending() {
        assertEquals(TransactionType.SPENDING, TransactionType.defaultFor(new BigDecimal("-3.20"), "Card Purchase"));
    }

    @Test
    void aPositiveCardPurchaseIsARefundSoDefaultsToSpending() {
        assertEquals(TransactionType.SPENDING, TransactionType.defaultFor(new BigDecimal("15.00"), "Card Purchase"));
        assertEquals(TransactionType.SPENDING, TransactionType.defaultFor(new BigDecimal("15.00"), "card purchase"));
    }

    @Test
    void moneyInWithNoCategoryDefaultsToIncome() {
        assertEquals(TransactionType.INCOME, TransactionType.defaultFor(BigDecimal.TEN, null));
    }

    @Test
    void zeroOrMissingAmountDefaultsToSpending() {
        assertEquals(TransactionType.SPENDING, TransactionType.defaultFor(BigDecimal.ZERO, null));
        assertEquals(TransactionType.SPENDING, TransactionType.defaultFor(null, null));
    }

    @Test
    void aTransactionWithNoStoredTypeUsesTheDefault() {
        Transaction transaction = new Transaction(LocalDate.now(), null, new BigDecimal("500"), "Funds Transfer", "SAVINGS", "");

        assertEquals(TransactionType.INCOME, transaction.getType());
    }

    @Test
    void aStoredTypeOverridesTheDefault() {
        Transaction transaction = new Transaction(LocalDate.now(), null, new BigDecimal("500"), "Funds Transfer", "SAVINGS", "");
        transaction.setType(TransactionType.TRANSFER);

        assertEquals(TransactionType.TRANSFER, transaction.getType());
    }
}
