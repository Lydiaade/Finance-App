package com.dto.request;

import java.math.BigDecimal;

// lifetimeLimit null keeps the Lifetime ISA limit already saved for the year.
public record IsaAllowanceRequest(BigDecimal amount, BigDecimal lifetimeLimit) {

    public IsaAllowanceRequest(BigDecimal amount) {
        this(amount, null);
    }
}
