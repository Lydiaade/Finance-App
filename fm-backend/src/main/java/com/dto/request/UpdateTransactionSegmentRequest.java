package com.dto.request;

// FM-19: body for PATCH /transactions/transaction/{id}/segment.
// applyToExisting governs ONLY whether other transactions sharing the same paid_to are
// retroactively renamed in this same request (AC-5 step 3) - it does NOT gate whether the
// paid_to -> segment rule is (re)established for future transactions, which happens
// unconditionally (AC-6/Flag F2, flagged at PR time as a judgment call).
// rememberForPayee (null means yes) controls whether the payee's future transactions get this
// segment: the "Always use this for [payee]" choice.
public record UpdateTransactionSegmentRequest(
        String segment,
        boolean applyToExisting,
        Boolean rememberForPayee
) {

    public UpdateTransactionSegmentRequest(String segment, boolean applyToExisting) {
        this(segment, applyToExisting, null);
    }

    public boolean remembersPayee() {
        return rememberForPayee == null || rememberForPayee;
    }
}
