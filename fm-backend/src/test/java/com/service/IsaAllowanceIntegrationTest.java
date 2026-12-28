package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.IsaKind;
import com.dto.Segment;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.IsaAllowanceRequest;
import com.dto.response.IsaAccountPaidInResponse;
import com.dto.response.IsaAllowanceResponse;
import com.repository.AccountRepository;
import com.repository.SegmentRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest
@Import({IsaService.class})
class IsaAllowanceIntegrationTest {

    @Autowired
    private IsaService isaService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private BankAccount current;
    private BankAccount cashIsa;
    private BankAccount stocksIsa;

    @BeforeEach
    void setUp() {
        current = account("Current", BankAccountType.CURRENT);
        cashIsa = isa("Cash ISA", BankAccountType.SAVINGS, IsaKind.CASH);
        stocksIsa = isa("Stocks and shares ISA", BankAccountType.INVESTMENTS, IsaKind.STOCKS_AND_SHARES);
        Segment isa = new Segment("ISA");
        isa.setCountsTowardsIsa(true);
        segmentRepository.save(isa);
        segmentRepository.save(new Segment("Savings"));
    }

    private BankAccount isa(String name, BankAccountType type, IsaKind kind) {
        BankAccount account = account(name, type);
        account.setIsaKind(kind);
        return accountRepository.save(account);
    }

    private BankAccount account(String name, BankAccountType type) {
        BankAccount account = new BankAccount(name, null, null, BigDecimal.ZERO, LocalDate.of(2020, 1, 1));
        account.setAccountType(type);
        return accountRepository.save(account);
    }

    private void add(BankAccount account, String date, String amount, String segment) {
        Transaction transaction = new Transaction(LocalDate.parse(date), account, new BigDecimal(amount), "Debit", "PAYEE", "");
        transaction.setSegment(segment);
        transaction.setType(TransactionType.TRANSFER);
        transactionRepository.save(transaction);
    }

    // Money moved from one account into another, with only this side known.
    private void move(BankAccount from, BankAccount to, String date, String amount) {
        Transaction transaction = new Transaction(LocalDate.parse(date), from, new BigDecimal(amount).negate(), "Debit", "MOVE", "");
        transaction.setTransferAccount(to);
        transaction.setType(TransactionType.TRANSFER);
        transaction.setSegment("Undefined");
        transactionRepository.save(transaction);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void whatWentIntoEachIsaIsListedAndMoneyCountedBySegmentIsKeptApart() {
        BankAccount lifetime = isa("Lifetime ISA", BankAccountType.SAVINGS, IsaKind.LIFETIME);
        move(current, cashIsa, "2026-05-01", "1000.00");
        move(current, lifetime, "2026-05-02", "300.00");
        move(current, lifetime, "2026-06-02", "200.00");
        add(current, "2026-07-01", "-50.00", "ISA");

        IsaAllowanceResponse year = isaService.getAllowance(2026);

        assertMoney("1550.00", year.paidIn());
        assertMoney("50.00", year.paidInWithoutAccount());
        assertEquals(List.of("Cash ISA", "Lifetime ISA", "Stocks and shares ISA"),
                year.isaAccounts().stream().map(IsaAccountPaidInResponse::name).toList());
        assertMoney("1000.00", year.isaAccounts().get(0).paidIn());
        assertMoney("500.00", year.isaAccounts().get(1).paidIn());
        assertMoney("0", year.isaAccounts().get(2).paidIn());
        assertMoney("500.00", year.lifetimePaidIn());
    }

    @Test
    void theLifetimeLimitIsStoredForEachTaxYearAndSuggestedForTheNext() {
        assertMoney("4000.00", isaService.getAllowance(2026).suggestedLifetimeLimit());
        assertNull(isaService.getAllowance(2026).lifetimeLimit());

        BankAccount lifetime = isa("Lifetime ISA", BankAccountType.SAVINGS, IsaKind.LIFETIME);
        move(current, lifetime, "2026-05-02", "1000.00");
        IsaAllowanceResponse saved = isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("20000"), new BigDecimal("4500")));

        assertMoney("4500.00", saved.lifetimeLimit());
        assertMoney("3500.00", saved.lifetimeLeft());
        assertMoney("4500.00", isaService.getAllowance(2027).suggestedLifetimeLimit());
        assertMoney("4500.00", isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("21000"))).lifetimeLimit());
        assertThrows(IllegalArgumentException.class,
                () -> isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("20000"), new BigDecimal("20001"))));
        assertThrows(IllegalArgumentException.class,
                () -> isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("20000"), new BigDecimal("-1"))));
        assertThrows(IllegalArgumentException.class,
                () -> isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("4000"))));
    }

    @Test
    void anIsaWhoseKindIsNotSetStillCounts() {
        BankAccount old = isa("Old ISA", BankAccountType.SAVINGS, IsaKind.NOT_SET);
        move(current, old, "2026-05-01", "800.00");
        add(old, "2026-06-01", "-100.00", "ISA");

        assertMoney("800.00", isaService.getAllowance(2026).paidIn());
    }

    @Test
    void markingAnAccountAsAnIsaLaterCountsWhatWasAlreadyMovedIntoIt() {
        BankAccount savings = account("Easy access", BankAccountType.SAVINGS);
        move(current, savings, "2026-05-01", "700.00");
        assertMoney("0", isaService.getAllowance(2026).paidIn());

        savings.setIsaKind(IsaKind.CASH);
        accountRepository.save(savings);

        assertMoney("700.00", isaService.getAllowance(2026).paidIn());
    }

    @Test
    void theTaxYearRunsFromTheSixthOfAprilToTheFifthOfApril() {
        assertEquals(2025, IsaService.taxYearStarting(LocalDate.of(2026, 4, 5)));
        assertEquals(2026, IsaService.taxYearStarting(LocalDate.of(2026, 4, 6)));
        assertEquals(2026, IsaService.taxYearStarting(LocalDate.of(2027, 1, 31)));

        IsaAllowanceResponse year = isaService.getAllowance(2026);
        assertEquals("2026/27", year.label());
        assertEquals(LocalDate.of(2026, 4, 6), year.startDate());
        assertEquals(LocalDate.of(2027, 4, 5), year.endDate());
    }

    @Test
    void newMoneyPaidInDuringTheTaxYearCounts() {
        add(current, "2026-04-05", "-1000.00", "ISA");
        add(current, "2026-04-06", "-2000.00", "ISA");
        add(current, "2026-12-01", "-500.00", "isa");
        add(current, "2027-04-05", "-500.00", "ISA");
        add(current, "2027-04-06", "-9999.00", "ISA");

        assertMoney("3000.00", isaService.getAllowance(2026).paidIn());
        assertMoney("1000.00", isaService.getAllowance(2025).paidIn());
    }

    @Test
    void growthTransfersBetweenIsasAndOtherSavingsDontCount() {
        add(current, "2026-05-01", "-2000.00", "ISA");
        add(cashIsa, "2026-05-01", "2000.00", "ISA");
        add(cashIsa, "2026-06-01", "-1500.00", "ISA");
        add(stocksIsa, "2026-06-01", "1500.00", "ISA");
        add(stocksIsa, "2026-07-01", "42.17", "ISA");
        add(current, "2026-08-01", "-300.00", "Savings");

        assertMoney("2000.00", isaService.getAllowance(2026).paidIn());
    }

    @Test
    void moneyFromSavingsInvestmentsOrACardIntoAnIsaIsNewMoney() {
        add(account("Easy access", BankAccountType.SAVINGS), "2026-05-01", "-5000.00", "ISA");
        add(account("General investments", BankAccountType.INVESTMENTS), "2026-05-02", "-1000.00", "ISA");
        add(account("Card", BankAccountType.CREDIT_CARD), "2026-05-03", "-100.00", "ISA");
        add(account("Untyped", null), "2026-05-04", "-10.00", "ISA");

        assertMoney("6110.00", isaService.getAllowance(2026).paidIn());
    }

    @Test
    void moneyTakenBackOutDoesntGiveAllowanceBack() {
        add(current, "2026-05-01", "-2000.00", "ISA");
        add(current, "2026-06-01", "500.00", "ISA");

        assertMoney("2000.00", isaService.getAllowance(2026).paidIn());
    }

    @Test
    void theAllowanceIsStoredForEachTaxYearAndSuggestedForTheNext() {
        add(current, "2026-05-01", "-3000.00", "ISA");

        IsaAllowanceResponse unset = isaService.getAllowance(2026);
        assertNull(unset.allowance());
        assertNull(unset.left());
        assertEquals(List.of("ISA"), unset.countingSegments());

        isaService.setAllowance(2025, new IsaAllowanceRequest(new BigDecimal("20000")));
        assertMoney("20000.00", isaService.getAllowance(2026).suggestedAllowance());

        IsaAllowanceResponse set = isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("20000")));
        assertMoney("20000.00", set.allowance());
        assertMoney("17000.00", set.left());
        assertNull(set.suggestedAllowance());

        isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("15000")));
        assertMoney("12000.00", isaService.getAllowance(2026).left());
    }

    @Test
    void anAllowanceMustBeSensible() {
        assertThrows(IllegalArgumentException.class, () -> isaService.setAllowance(2026, new IsaAllowanceRequest(null)));
        assertThrows(IllegalArgumentException.class, () -> isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("-1"))));
        assertThrows(IllegalArgumentException.class, () -> isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("2000000"))));
        assertThrows(IllegalArgumentException.class, () -> isaService.setAllowance(1999, new IsaAllowanceRequest(new BigDecimal("20000"))));
        assertThrows(IllegalArgumentException.class, () -> isaService.getAllowance(999999999));
    }

    @Test
    void nothingCountsUntilASegmentIsMarked() {
        segmentRepository.findAll().forEach(segment -> {
            segment.setCountsTowardsIsa(false);
            segmentRepository.save(segment);
        });
        add(current, "2026-05-01", "-2000.00", "ISA");

        IsaAllowanceResponse year = isaService.getAllowance(2026);
        assertMoney("0", year.paidIn());
        assertEquals(List.of(), year.countingSegments());
    }
}
