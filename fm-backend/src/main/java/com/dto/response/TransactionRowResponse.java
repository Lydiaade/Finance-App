package com.dto.response;

import com.dto.Transaction;
import com.dto.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

// A transaction in a list (the monthly review, the Transactions page), with its account's name for
// display. Field names match the Transaction JSON the older transaction table reads.
public record TransactionRowResponse(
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

    public static TransactionRowResponse from(Transaction transaction) {
        return new TransactionRowResponse(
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
