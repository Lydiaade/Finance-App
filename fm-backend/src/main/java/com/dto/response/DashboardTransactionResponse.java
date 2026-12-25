package com.dto.response;

import com.dto.Transaction;
import com.dto.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

// A transaction on the monthly review, with its account's name for display. Field names match the
// Transaction JSON the transaction table already reads.
public record DashboardTransactionResponse(
        int id,
        LocalDate date,
        BigDecimal amount,
        String category,
        String paid_to,
        String memo,
        String segment,
        TransactionType type,
        String accountName
) {

    public static DashboardTransactionResponse from(Transaction transaction) {
        return new DashboardTransactionResponse(
                transaction.getId(),
                transaction.getDate(),
                transaction.getAmount(),
                transaction.getCategory(),
                transaction.getPaid_to(),
                transaction.getMemo(),
                transaction.getSegment(),
                transaction.getType(),
                transaction.getAccount().getName());
    }
}
