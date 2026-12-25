package com.dto.response;

import com.dto.BankAccount;
import com.dto.Transaction;
import com.dto.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;

// A transaction in a list (the monthly review, the Transactions page), with its account's name for
// display. Field names match the Transaction JSON the older transaction table reads. For a move
// between your accounts, transferAccountId and transferAccountName are the other account, and
// linked says whether its other side is known.
public record TransactionRowResponse(
        int id,
        LocalDate date,
        BigDecimal amount,
        String category,
        String paid_to,
        String memo,
        String segment,
        TransactionType type,
        String accountName,
        Integer transferAccountId,
        String transferAccountName,
        boolean linked
) {

    public TransactionRowResponse(int id, LocalDate date, BigDecimal amount, String category, String paid_to,
                                  String memo, String segment, TransactionType type, String accountName) {
        this(id, date, amount, category, paid_to, memo, segment, type, accountName, null, null, false);
    }

    public static TransactionRowResponse from(Transaction transaction) {
        BankAccount transferAccount = transaction.getTransferAccount();
        return new TransactionRowResponse(
                transaction.getId(),
                transaction.getDate(),
                transaction.getAmount(),
                transaction.getCategory(),
                transaction.getPaid_to(),
                transaction.getMemo(),
                transaction.getSegment(),
                transaction.getType(),
                transaction.getAccount().getName(),
                transferAccount == null ? null : transferAccount.getId(),
                transferAccount == null ? null : transferAccount.getName(),
                transaction.getLinkedTransaction() != null);
    }
}
