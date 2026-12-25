package com.dto.request;

import com.dto.DateFormatOption;
import com.dto.ImportPreset;

public record ColumnMatchRequest(
        String dateColumn,
        String payeeColumn,
        String amountColumn,
        String moneyInColumn,
        String moneyOutColumn,
        String noteColumn,
        String accountColumn,
        String categoryColumn,
        DateFormatOption dateFormat,
        Boolean purchasesPositive,
        ImportPreset preset
) {

    public ColumnMatchRequest(String dateColumn, String payeeColumn, String amountColumn, String moneyInColumn,
                              String moneyOutColumn, String noteColumn, String accountColumn, String categoryColumn,
                              DateFormatOption dateFormat, Boolean purchasesPositive) {
        this(dateColumn, payeeColumn, amountColumn, moneyInColumn, moneyOutColumn, noteColumn, accountColumn,
                categoryColumn, dateFormat, purchasesPositive, null);
    }
}
