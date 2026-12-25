package com.service;

import com.dto.BankAccountType;
import com.dto.Transaction;

import java.math.BigDecimal;

// How a move between two of your own accounts counts, from the two account types. A move is
// counted once: on the side in the account that doesn't hold savings, or on the only side known.
public final class MoveRules {

    private MoveRules() {
    }

    // Into savings, an ISA, investments or a pension is saved; back out again takes it off. A move
    // between two everyday accounts, or paying off a card or loan, is neither spending nor saving.
    public static BigDecimal saved(Transaction move) {
        boolean hereHoldsSavings = holdsSavings(move.getAccount().getAccountType());
        boolean thereHoldsSavings = holdsSavings(move.getTransferAccount().getAccountType());
        if (hereHoldsSavings == thereHoldsSavings || (hereHoldsSavings && move.getLinkedTransaction() != null)) {
            return BigDecimal.ZERO;
        }
        return hereHoldsSavings ? move.getAmount() : move.getAmount().negate();
    }

    // New money into an ISA, from any account that isn't an ISA. Money taken back out doesn't
    // give allowance back, and moves between ISAs don't count.
    public static BigDecimal isaPaidIn(Transaction move) {
        boolean hereIsIsa = move.getAccount().getAccountType() == BankAccountType.ISA;
        boolean thereIsIsa = move.getTransferAccount().getAccountType() == BankAccountType.ISA;
        if (hereIsIsa == thereIsIsa) {
            return BigDecimal.ZERO;
        }
        if (thereIsIsa) {
            return move.getAmount().signum() < 0 ? move.getAmount().negate() : BigDecimal.ZERO;
        }
        boolean counted = move.getLinkedTransaction() != null;
        return !counted && move.getAmount().signum() > 0 ? move.getAmount() : BigDecimal.ZERO;
    }

    public static boolean holdsSavings(BankAccountType type) {
        return type != null && type.holdsSavings();
    }
}
