package com.dto;

import jakarta.persistence.*;

// Two transactions someone said aren't the same move, so they aren't suggested again. Plain ids
// rather than links, so deleting either transaction needs nothing extra.
@Entity
@Table(name = "dismissed_transfer_pairs")
public class DismissedTransferPair {
    @Id
    @SequenceGenerator(name = "dismissed_transfer_pair_id_sequence", sequenceName = "dismissed_transfer_pair_id_sequence", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "dismissed_transfer_pair_id_sequence")
    private int id;

    private int outTransactionId;

    private int inTransactionId;

    public DismissedTransferPair() {
    }

    public DismissedTransferPair(int outTransactionId, int inTransactionId) {
        this.outTransactionId = outTransactionId;
        this.inTransactionId = inTransactionId;
    }

    public int getOutTransactionId() {
        return outTransactionId;
    }

    public int getInTransactionId() {
        return inTransactionId;
    }
}
