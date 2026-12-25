package com.dto;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

// A segment's monthly budget from startMonth (always the 1st of a month) until a later row for the
// same segment takes over, so changing a budget doesn't rewrite earlier months.
@Entity
@Table(name = "segment_budget", uniqueConstraints = @UniqueConstraint(columnNames = {"segment_id", "startMonth"}))
public class SegmentBudget {

    @Id
    @SequenceGenerator(
            name = "segment_budget_id_sequence",
            sequenceName = "segment_budget_id_sequence",
            allocationSize = 1
    )
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "segment_budget_id_sequence"
    )
    private int id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "segment_id")
    private Segment segment;

    private BigDecimal monthlyAmount;

    // What was typed in, and whether per month or per year, so £1,200 a year shows that way again.
    // Null for budgets saved before this existed, which were entered as monthly amounts.
    private BigDecimal enteredAmount;

    @Enumerated(EnumType.STRING)
    private BudgetPeriod period;

    private LocalDate startMonth;

    public SegmentBudget() {
    }

    public SegmentBudget(Segment segment, BigDecimal monthlyAmount, LocalDate startMonth) {
        this.segment = segment;
        this.monthlyAmount = monthlyAmount;
        this.startMonth = startMonth;
    }

    public int getId() {
        return id;
    }

    public Segment getSegment() {
        return segment;
    }

    public BigDecimal getMonthlyAmount() {
        return monthlyAmount;
    }

    public void setMonthlyAmount(BigDecimal monthlyAmount) {
        setAmount(monthlyAmount, monthlyAmount, BudgetPeriod.MONTH);
    }

    public void setAmount(BigDecimal monthlyAmount, BigDecimal enteredAmount, BudgetPeriod period) {
        this.monthlyAmount = monthlyAmount;
        this.enteredAmount = enteredAmount;
        this.period = period;
    }

    public BigDecimal getEnteredAmount() {
        return enteredAmount == null ? monthlyAmount : enteredAmount;
    }

    public BudgetPeriod getPeriod() {
        return period == null ? BudgetPeriod.MONTH : period;
    }

    public LocalDate getStartMonth() {
        return startMonth;
    }
}
