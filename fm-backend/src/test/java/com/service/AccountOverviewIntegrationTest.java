package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.FileUpload;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.response.AccountMonthResponse;
import com.dto.response.AccountSummaryResponse;
import com.repository.AccountRepository;
import com.repository.FileUploadRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest
@Import({AccountService.class, FinanceManagerService.class, SegmentService.class, BudgetService.class, TransferService.class})
class AccountOverviewIntegrationTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);

    @Autowired
    private AccountService accountService;

    @Autowired
    private SegmentService segmentService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private FileUploadRepository fileUploadRepository;

    private BankAccount everyday;
    private BankAccount savings;

    @BeforeEach
    void setUp() {
        segmentService.ensureStartingSegments();
        everyday = account("Everyday account", BankAccountType.CURRENT, "1000.00", LocalDate.of(2026, 11, 1));
        savings = account("Rainy day", BankAccountType.SAVINGS, "4000.00", LocalDate.of(2026, 11, 1));
    }

    private BankAccount account(String name, BankAccountType type, String balance, LocalDate from) {
        BankAccount account = new BankAccount(name, null, null, new BigDecimal(balance), from);
        account.setAccountType(type);
        return accountRepository.save(account);
    }

    private void add(BankAccount account, String date, String amount, String segment, TransactionType type) {
        Transaction transaction = new Transaction(LocalDate.parse(date), account, new BigDecimal(amount), "Debit", "PAYEE", "");
        transaction.setSegment(segment);
        transaction.setType(type);
        transactionRepository.save(transaction);
    }

    private void imported(BankAccount account, LocalDateTime at) {
        fileUploadRepository.save(new FileUpload(null, "statement.csv", 0, 0, at, new ArrayList<>(), account));
    }

    @Test
    void eachAccountHasItsBalanceWorkedOutAndWhenItWasLastImported() {
        add(everyday, "2026-10-30", "-99.00", "Supermarket", null);
        add(everyday, "2026-12-16", "2500.00", "Salary", null);
        add(everyday, "2026-12-20", "-42.18", "Supermarket", null);
        imported(everyday, LocalDateTime.of(2026, 12, 2, 9, 0));
        imported(everyday, LocalDateTime.of(2026, 12, 20, 9, 0));

        List<AccountSummaryResponse> summaries = accountService.getAccountSummaries();

        AccountSummaryResponse first = summaries.get(0);
        assertEquals("Everyday account", first.name());
        assertEquals(0, new BigDecimal("3457.82").compareTo(first.balance()));
        assertEquals(0, new BigDecimal("1000.00").compareTo(first.balanceFrom()));
        assertEquals(LocalDate.of(2026, 11, 1), first.balanceFromDate());
        assertEquals(LocalDateTime.of(2026, 12, 20, 9, 0), first.lastImportedAt());
        assertEquals(BankAccountType.SAVINGS, summaries.get(1).accountType());
        assertNull(summaries.get(1).lastImportedAt());
    }

    @Test
    void anAccountsMonthSplitsIntoMoneyInMoneyOutAndMovedToSavings() throws FileNotFoundException {
        add(everyday, "2026-12-16", "2500.00", "Salary", null);
        add(everyday, "2026-12-03", "40.00", "Repayments from others", null);
        add(everyday, "2026-12-20", "-42.18", "Supermarket", null);
        add(everyday, "2026-12-14", "-300.00", "Credit card payment", TransactionType.TRANSFER);
        add(everyday, "2026-12-15", "-500.00", "Savings", TransactionType.TRANSFER);
        add(everyday, "2026-12-28", "100.00", "Savings", TransactionType.TRANSFER);
        add(everyday, "2026-11-30", "-999.00", "Supermarket", null);

        AccountMonthResponse month = accountService.getAccountMonth(everyday.getId(), DECEMBER);

        assertEquals(DECEMBER, month.month());
        assertEquals(0, new BigDecimal("2540.00").compareTo(month.moneyIn()));
        assertEquals(0, new BigDecimal("342.18").compareTo(month.moneyOut()));
        assertEquals(0, new BigDecimal("400.00").compareTo(month.movedToSavings()));
    }

    @Test
    void aSavingsAccountsOwnSideOfAMoveIsMoneyInNotMovedToSavings() throws FileNotFoundException {
        add(savings, "2026-12-15", "500.00", "Savings", TransactionType.TRANSFER);

        AccountMonthResponse month = accountService.getAccountMonth(savings.getId(), DECEMBER);

        assertEquals(0, new BigDecimal("500.00").compareTo(month.moneyIn()));
        assertEquals(0, month.movedToSavings().signum());
    }

    @Test
    void aSavingsSegmentThatIsntATransferIsMoneyOut() throws FileNotFoundException {
        add(everyday, "2026-12-15", "-500.00", "Savings", TransactionType.SPENDING);

        AccountMonthResponse month = accountService.getAccountMonth(everyday.getId(), DECEMBER);

        assertEquals(0, new BigDecimal("500.00").compareTo(month.moneyOut()));
        assertEquals(0, month.movedToSavings().signum());
    }

    @Test
    void anEmptyMonthIsAllZeroAndAMissingAccountIsNotFound() throws FileNotFoundException {
        AccountMonthResponse month = accountService.getAccountMonth(everyday.getId(), DECEMBER);

        assertEquals(0, month.moneyIn().signum());
        assertEquals(0, month.moneyOut().signum());
        assertEquals(0, month.movedToSavings().signum());
        assertThrows(FileNotFoundException.class, () -> accountService.getAccountMonth(9999, DECEMBER));
    }
}
