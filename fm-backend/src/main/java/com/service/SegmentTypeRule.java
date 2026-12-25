package com.service;

import com.dto.Segment;
import com.dto.SegmentRole;
import com.dto.Transaction;
import com.dto.TransactionType;

// Moves to savings and card payments only count correctly as transfers, so giving a transaction a
// Savings or Transfer only segment makes it a transfer. Moving a transfer out of such a segment puts
// its type back to the default for its amount, so it isn't left out of spending by mistake.
public final class SegmentTypeRule {

    private SegmentTypeRule() {
    }

    public static void apply(Transaction transaction, Segment previous, Segment next) {
        if (isTransferSegment(next)) {
            transaction.setType(TransactionType.TRANSFER);
        } else if (isTransferSegment(previous) && transaction.getType() == TransactionType.TRANSFER) {
            transaction.setType(null);
        }
    }

    public static boolean isTransferSegment(Segment segment) {
        if (segment == null) {
            return false;
        }
        SegmentRole role = StartingSegments.effectiveRole(segment);
        return role == SegmentRole.SAVINGS || role == SegmentRole.TRANSFER_ONLY;
    }
}
