package com.dto.response;

import com.dto.IsaKind;

import java.math.BigDecimal;

// New money paid into one ISA account during the tax year.
public record IsaAccountPaidInResponse(int accountId, String name, IsaKind isaKind, BigDecimal paidIn) {
}
