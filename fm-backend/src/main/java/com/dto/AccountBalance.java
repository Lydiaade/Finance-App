package com.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

// A balance entered for an account on a date, such as a pension statement. Each one is kept, so
// the account has a history; the latest one is what its balance is worked out from.
@Entity
@Table(name = "account_balances")
public class AccountBalance {
    @Id
    @SequenceGenerator(name = "account_balance_id_sequence", sequenceName = "account_balance_id_sequence", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "account_balance_id_sequence")
    private int id;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "account_id", nullable = false)
    private BankAccount account;

    @Column(nullable = false)
    private BigDecimal balance;

    @Column(nullable = false)
    private LocalDate balanceDate;

    private LocalDateTime recordedAt;

    public AccountBalance() {
    }

    public AccountBalance(BankAccount account, BigDecimal balance, LocalDate balanceDate) {
        this.account = account;
        this.balance = balance;
        this.balanceDate = balanceDate;
        this.recordedAt = LocalDateTime.now();
    }

    public int getId() {
        return id;
    }

    public BankAccount getAccount() {
        return account;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public LocalDate getBalanceDate() {
        return balanceDate;
    }

    public LocalDateTime getRecordedAt() {
        return recordedAt;
    }
}
