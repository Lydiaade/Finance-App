package com.service;

import java.math.BigDecimal;
import java.time.LocalDate;

// The balance an account's current balance is worked out from: an amount on a date, with only
// transactions after that date added to it. A null date means every transaction counts.
public record BalanceAnchor(BigDecimal amount, LocalDate date) {
}
