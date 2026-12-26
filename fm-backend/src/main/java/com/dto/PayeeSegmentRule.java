package com.dto;

import jakarta.persistence.*;

import java.util.Objects;

// FM-19: represents an ongoing, user-established classification rule - "transactions paid to X
// should default to segment Y going forward" - established whenever a user edits a transaction's
// segment (TransactionService.updateTransactionSegment). Consulted by CSVHelper on import and by
// TransactionService.addManualTransaction when no explicit segment is supplied. At most one rule
// per match type and paid_to, enforced by the service and by the database (V2__unique_payee_rules,
// which also makes "contains" patterns unique ignoring case).
@Entity
@Table(name = "payee_segment_rules",
        uniqueConstraints = @UniqueConstraint(name = "uk_payee_segment_rules_match_type_paid_to",
                columnNames = {"matchType", "paid_to"}))
public class PayeeSegmentRule {

    @Id
    @SequenceGenerator(
            name = "payee_segment_rule_id_sequence",
            sequenceName = "payee_segment_rule_id_sequence",
            allocationSize = 1
    )
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "payee_segment_rule_id_sequence"
    )
    private int id;

    @Column(nullable = false)
    private String paid_to;
    private String segment;

    // Rules saved before "contains" rules existed were made exact matches by V2__unique_payee_rules.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PayeeMatchType matchType = PayeeMatchType.EXACT;

    // Set when the payee's payments are moves to one of your accounts; segment is then "Undefined".
    @ManyToOne
    @JoinColumn(name = "transfer_account_id")
    private BankAccount transferAccount;

    public PayeeSegmentRule() {
    }

    public PayeeSegmentRule(String paid_to, String segment) {
        this.paid_to = paid_to;
        this.segment = segment;
    }

    public PayeeSegmentRule(String paid_to, String segment, PayeeMatchType matchType) {
        this.paid_to = paid_to;
        this.segment = segment;
        this.matchType = matchType;
    }

    public PayeeMatchType getMatchType() {
        return matchType == null ? PayeeMatchType.EXACT : matchType;
    }

    public BankAccount getTransferAccount() {
        return transferAccount;
    }

    public void setTransferAccount(BankAccount transferAccount) {
        this.transferAccount = transferAccount;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getPaid_to() {
        return paid_to;
    }

    public void setPaid_to(String paid_to) {
        this.paid_to = paid_to;
    }

    public String getSegment() {
        return segment;
    }

    public void setSegment(String segment) {
        this.segment = segment;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PayeeSegmentRule that = (PayeeSegmentRule) o;
        return Objects.equals(id, that.id) && Objects.equals(paid_to, that.paid_to) && Objects.equals(segment, that.segment);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, paid_to, segment);
    }

    @Override
    public String toString() {
        return "PayeeSegmentRule{" +
                "id=" + id +
                ", paid_to='" + paid_to + '\'' +
                ", segment='" + segment + '\'' +
                '}';
    }
}
