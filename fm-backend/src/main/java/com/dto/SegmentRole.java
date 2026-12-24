package com.dto;

// What a segment means for the monthly totals (docs/finance-rules.md), so the totals don't depend
// on segment or group names.
public enum SegmentRole {
    TAKE_HOME_PAY,
    OTHER_INCOME,
    SPENDING,
    REPAYMENT,
    GIVING,
    SAVINGS,
    TRANSFER_ONLY
}
