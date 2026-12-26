package com.dto;

import jakarta.persistence.*;

// Mirrors PayeeSegmentRule: the type a user last chose for a payee, applied to that payee's
// future transactions on import and manual add.
@Entity
@Table(name = "payee_type_rules",
        uniqueConstraints = @UniqueConstraint(name = "uk_payee_type_rules_paid_to", columnNames = "paid_to"))
public class PayeeTypeRule {

    @Id
    @SequenceGenerator(
            name = "payee_type_rule_id_sequence",
            sequenceName = "payee_type_rule_id_sequence",
            allocationSize = 1
    )
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "payee_type_rule_id_sequence"
    )
    private int id;

    @Column(nullable = false)
    private String paid_to;

    @Enumerated(EnumType.STRING)
    private TransactionType type;

    public PayeeTypeRule() {
    }

    public PayeeTypeRule(String paid_to, TransactionType type) {
        this.paid_to = paid_to;
        this.type = type;
    }

    public int getId() {
        return id;
    }

    public String getPaid_to() {
        return paid_to;
    }

    public TransactionType getType() {
        return type;
    }

    public void setType(TransactionType type) {
        this.type = type;
    }
}
