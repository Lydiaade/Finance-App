package com.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

@Entity
public class Transaction {

    @Id
    @SequenceGenerator(
            name = "transaction_id_sequence",
            sequenceName = "transaction_id_sequence",
            allocationSize = 1
    )
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "transaction_id_sequence"
    )
    private int id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", referencedColumnName = "id")
    @JsonIgnore
    private BankAccount account;

    private LocalDate date;
    private BigDecimal amount;
    private String category;
    private String paid_to;
    private String memo;
    private String segment = "Undefined";

    // Null until set by the user or a payee rule; getType() then falls back to a default from the
    // amount, so rows saved before this column existed need no backfill.
    @Enumerated(EnumType.STRING)
    private TransactionType type;

    // FM-23: nullable so manually-added transactions (no CSV upload behind them) can persist with
    // fileUpload = null. CSV-imported transactions are unaffected - CSVHelper always assigns a
    // FileUpload before save, that behavior is unchanged; this only relaxes the DB constraint.
    @ManyToOne
    @JoinColumn(name = "file_upload_id", referencedColumnName = "id", nullable = true)
    @JsonIgnore
    private FileUpload fileUpload;

    // Money moved between your own accounts: the other account. Null for everything else.
    @ManyToOne
    @JoinColumn(name = "transfer_account_id")
    @JsonIgnore
    private BankAccount transferAccount;

    // The other side of the move, once both sides are known and linked.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "linked_transaction_id")
    @JsonIgnore
    private Transaction linkedTransaction;

    // True for a side the app added because the other account has no bank file. Null means false.
    private Boolean addedByApp;

    // True for a move whose account you chose, rather than a payee rule. Null means false.
    private Boolean moveChosen;

    public Transaction(String date, BankAccount account, BigDecimal amount, String category, String paid_to, String memo) {
        this.date = transformStringToDate(date);
        this.account = account;
        this.amount = amount;
        this.category = category;
        this.paid_to = paid_to;
        this.memo = memo;
    }

    // FM-23: used by the manual "add transaction" path, which already has a real LocalDate
    // (parsed by Jackson's jsr310 module from ISO yyyy-MM-dd) and must not go through
    // transformStringToDate - that parser expects d/M/yyyy (CSV format) and would throw on ISO input.
    public Transaction(LocalDate date, BankAccount account, BigDecimal amount, String category, String paid_to, String memo) {
        this.date = date;
        this.account = account;
        this.amount = amount;
        this.category = category;
        this.paid_to = paid_to;
        this.memo = memo;
    }

    public Transaction(String date, BankAccount account, BigDecimal amount, String category, String paid_to, String memo, Segment segment) {
        this.date = transformStringToDate(date);
        this.account = account;
        this.amount = amount;
        this.category = category;
        this.paid_to = paid_to;
        this.memo = memo;
        this.segment = segment.getName();
    }

    public Transaction(int id, BankAccount account, LocalDate date, BigDecimal amount, String category, String paid_to, String memo, String segment, FileUpload fileUpload) {
        this.id = id;
        this.account = account;
        this.date = date;
        this.amount = amount;
        this.category = category;
        this.paid_to = paid_to;
        this.memo = memo;
        this.segment = segment;
        this.fileUpload = fileUpload;
    }

    public Transaction(int id, BankAccount account, LocalDate date, BigDecimal amount, String category, String paid_to, String memo, FileUpload fileUpload) {
        this.id = id;
        this.account = account;
        this.date = date;
        this.amount = amount;
        this.category = category;
        this.paid_to = paid_to;
        this.memo = memo;
        this.fileUpload = fileUpload;
    }


    public Transaction() {
    }

    private LocalDate transformStringToDate(String date) {
        String[] dateList = date.split("/");
        int day = Integer.parseInt(dateList[0]);
        int month = Integer.parseInt(dateList[1]);
        int year = Integer.parseInt(dateList[2]);
        return LocalDate.of(year, month, day);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public BankAccount getAccount() {
        return account;
    }

    public void setAccount(BankAccount account) {
        this.account = account;
    }

    public String getSegment() {
        return segment;
    }

    public void setSegment(Segment segment) {
        this.segment = segment.getName();
    }

    public void setSegment(String segment) {
        this.segment = segment;
    }

    public TransactionType getType() {
        return type != null ? type : TransactionType.defaultFor(amount, category);
    }

    public void setType(TransactionType type) {
        this.type = type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getPaid_to() {
        return paid_to;
    }

    public void setPaid_to(String paid_to) {
        this.paid_to = paid_to;
    }

    public String getMemo() {
        return memo;
    }

    public void setMemo(String memo) {
        this.memo = memo;
    }

    public BankAccount getTransferAccount() {
        return transferAccount;
    }

    public void setTransferAccount(BankAccount transferAccount) {
        this.transferAccount = transferAccount;
    }

    public Transaction getLinkedTransaction() {
        return linkedTransaction;
    }

    public void setLinkedTransaction(Transaction linkedTransaction) {
        this.linkedTransaction = linkedTransaction;
    }

    public boolean isAddedByApp() {
        return Boolean.TRUE.equals(addedByApp);
    }

    public void setAddedByApp(boolean addedByApp) {
        this.addedByApp = addedByApp;
    }

    public boolean isMoveChosen() {
        return Boolean.TRUE.equals(moveChosen);
    }

    public void setMoveChosen(boolean moveChosen) {
        this.moveChosen = moveChosen;
    }

    // Whether the user or a payee rule set the type, rather than it coming from the amount.
    public boolean hasChosenType() {
        return type != null;
    }

    public boolean isMove() {
        return transferAccount != null;
    }

    public void setFileUpload(FileUpload fileUpload) {
        this.fileUpload = fileUpload;
    }

    public FileUpload getFileUpload() {
        return fileUpload;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Transaction that = (Transaction) o;
        return Objects.equals(id, that.id) && Objects.equals(account, that.account) && Objects.equals(segment, that.segment) && Objects.equals(date, that.date) && Objects.equals(amount, that.amount) && Objects.equals(category, that.category) && Objects.equals(paid_to, that.paid_to) && Objects.equals(memo, that.memo);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, account, segment, date, amount, category, paid_to, memo);
    }

    @Override
    public String toString() {
        return "Transaction{" +
                "id=" + id +
                ", account=" + account +
                ", segment=" + segment +
                ", date=" + date +
                ", amount=" + amount +
                ", category='" + category + '\'' +
                ", paid_to='" + paid_to + '\'' +
                ", memo='" + memo + '\'' +
                '}';
    }
}
