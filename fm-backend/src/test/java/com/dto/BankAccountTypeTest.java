package com.dto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BankAccountTypeTest {

    private final BankAccountTypeConverter converter = new BankAccountTypeConverter();

    @Test
    void theOldDebitAndCreditValuesReadAsCurrentAndCreditCard() {
        assertEquals(BankAccountType.CURRENT, converter.convertToEntityAttribute("DEBIT"));
        assertEquals(BankAccountType.CREDIT_CARD, converter.convertToEntityAttribute("CREDIT"));
        assertEquals(BankAccountType.SAVINGS, converter.convertToEntityAttribute("SAVINGS"));
        assertNull(converter.convertToEntityAttribute(null));
    }

    @Test
    void typesAreSavedByName() {
        assertEquals("INVESTMENTS", converter.convertToDatabaseColumn(BankAccountType.INVESTMENTS));
        assertNull(converter.convertToDatabaseColumn(null));
    }

    @Test
    void savingsInvestmentsAndPensionsHoldSavings() {
        assertTrue(BankAccountType.SAVINGS.holdsSavings());
        assertTrue(BankAccountType.INVESTMENTS.holdsSavings());
        assertTrue(BankAccountType.PENSION.holdsSavings());
        assertFalse(BankAccountType.CURRENT.holdsSavings());
        assertFalse(BankAccountType.CREDIT_CARD.holdsSavings());
        assertFalse(BankAccountType.LOAN.holdsSavings());
    }

    @Test
    void anUnknownTypeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> BankAccountType.fromStored("MORTGAGE"));
        assertEquals(BankAccountType.LOAN, BankAccountType.fromStored(" loan "));
    }
}
