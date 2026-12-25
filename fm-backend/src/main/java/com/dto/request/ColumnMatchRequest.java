package com.dto.request;

import com.dto.DateFormatOption;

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
        Boolean purchasesPositive
) {
}
