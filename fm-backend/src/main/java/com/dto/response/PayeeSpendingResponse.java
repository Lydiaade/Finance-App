package com.dto.response;

import java.math.BigDecimal;

public record PayeeSpendingResponse(String payee, BigDecimal amount) {
}
