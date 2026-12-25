package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.Segment;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.IsaAllowanceRequest;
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
        cashIsa = account("Cash ISA", BankAccountType.ISA);
        stocksIsa = account("Stocks and shares ISA", BankAccountType.ISA);
        Segment isa = new Segment("ISA");
        isa.setCountsTowardsIsa(true);
        segmentRepository.save(isa);
        segmentRepository.save(new Segment("Savings"));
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

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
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
