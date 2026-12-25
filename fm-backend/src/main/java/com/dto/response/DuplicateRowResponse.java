package com.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

// A file row not imported because it looks like one already saved. reason says why when it isn't
// the usual same date, amount, payee and note (e.g. it matches a move you added).
public record DuplicateRowResponse(int rowNumber, LocalDate date, BigDecimal amount, String category, String paid_to,
                                   String memo, String reason) {

    public DuplicateRowResponse(int rowNumber, LocalDate date, BigDecimal amount, String category, String paid_to, String memo) {
        this(rowNumber, date, amount, category, paid_to, memo, null);
    }
}
