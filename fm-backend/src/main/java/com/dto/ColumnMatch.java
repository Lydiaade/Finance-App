package com.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

// Which column of an account's bank files holds what. Column names are matched ignoring case.
// Either amountColumn, or moneyInColumn and/or moneyOutColumn, is set. noteColumn,
// accountColumn and categoryColumn are optional.
@Entity
@Table(name = "column_matches")
public class ColumnMatch {
    @Id
    @SequenceGenerator(name = "column_match_id_sequence", sequenceName = "column_match_id_sequence", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "column_match_id_sequence")
    private int id;

    @JsonIgnore
    @OneToOne
    @JoinColumn(name = "account_id", nullable = false, unique = true)
    private BankAccount account;

    private String dateColumn;
    private String payeeColumn;
    private String amountColumn;
    private String moneyInColumn;
    private String moneyOutColumn;
    private String noteColumn;
    private String accountColumn;
    private String categoryColumn;

    @Enumerated(EnumType.STRING)
    private DateFormatOption dateFormat;

    private boolean purchasesPositive;

    @Enumerated(EnumType.STRING)
    private ImportPreset preset;

    public ColumnMatch() {
    }

    public static ColumnMatch barclays(BankAccount account) {
        ColumnMatch match = new ColumnMatch();
        match.account = account;
        match.dateColumn = "Date";
        match.payeeColumn = "Memo";
        match.amountColumn = "Amount";
        match.accountColumn = "Account";
        match.categoryColumn = "Subcategory";
        match.dateFormat = DateFormatOption.DAY_MONTH_YEAR;
        match.purchasesPositive = false;
        match.preset = ImportPreset.BARCLAYS;
        return match;
    }

    public int getId() {
        return id;
    }

    public BankAccount getAccount() {
        return account;
    }

    public void setAccount(BankAccount account) {
        this.account = account;
    }

    public String getDateColumn() {
        return dateColumn;
    }

    public void setDateColumn(String dateColumn) {
        this.dateColumn = dateColumn;
    }

    public String getPayeeColumn() {
        return payeeColumn;
    }

    public void setPayeeColumn(String payeeColumn) {
        this.payeeColumn = payeeColumn;
    }

    public String getAmountColumn() {
        return amountColumn;
    }

    public void setAmountColumn(String amountColumn) {
        this.amountColumn = amountColumn;
    }

    public String getMoneyInColumn() {
        return moneyInColumn;
    }

    public void setMoneyInColumn(String moneyInColumn) {
        this.moneyInColumn = moneyInColumn;
    }

    public String getMoneyOutColumn() {
        return moneyOutColumn;
    }

    public void setMoneyOutColumn(String moneyOutColumn) {
        this.moneyOutColumn = moneyOutColumn;
    }

    public String getNoteColumn() {
        return noteColumn;
    }

    public void setNoteColumn(String noteColumn) {
        this.noteColumn = noteColumn;
    }

    public String getAccountColumn() {
        return accountColumn;
    }

    public void setAccountColumn(String accountColumn) {
        this.accountColumn = accountColumn;
    }

    public String getCategoryColumn() {
        return categoryColumn;
    }

    public void setCategoryColumn(String categoryColumn) {
        this.categoryColumn = categoryColumn;
    }

    public DateFormatOption getDateFormat() {
        return dateFormat;
    }

    public void setDateFormat(DateFormatOption dateFormat) {
        this.dateFormat = dateFormat;
    }

    public boolean isPurchasesPositive() {
        return purchasesPositive;
    }

    public void setPurchasesPositive(boolean purchasesPositive) {
        this.purchasesPositive = purchasesPositive;
    }

    public ImportPreset getPreset() {
        return preset;
    }

    public void setPreset(ImportPreset preset) {
        this.preset = preset;
    }
}
