package com.dto;

import jakarta.persistence.*;

import java.math.BigDecimal;

// The ISA allowance for one tax year, which starts on 6 April of startYear. Entered by the user,
// never fixed in the code, because it can change between tax years.
@Entity
@Table(name = "isa_allowances")
public class IsaAllowance {
    @Id
    @SequenceGenerator(name = "isa_allowance_id_sequence", sequenceName = "isa_allowance_id_sequence", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "isa_allowance_id_sequence")
    private int id;

    @Column(nullable = false, unique = true)
    private int startYear;

    @Column(nullable = false)
    private BigDecimal amount;

    public IsaAllowance() {
    }

    public IsaAllowance(int startYear, BigDecimal amount) {
        this.startYear = startYear;
        this.amount = amount;
    }

    public int getId() {
        return id;
    }

    public int getStartYear() {
        return startYear;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }
}
