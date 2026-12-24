package com.service;

import com.dto.BankAccount;
import com.dto.Transaction;
import com.repository.AccountRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Dictionary;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@Import(FinanceManagerService.class)
public class FinanceManagerServiceTest {

    private static final LocalDate OPENING_DATE = LocalDate.of(2026, 1, 1);

    @Autowired
    private FinanceManagerService service;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private BankAccount newAccount(String sortCode, BigDecimal openingBalance, LocalDate openingDate) {
        return accountRepository.save(new BankAccount("Account " + sortCode, sortCode, "12345678", openingBalance, openingDate));
    }

    private void addTransaction(BankAccount account, LocalDate date, String amount) {
        transactionRepository.save(new Transaction(date, account, new BigDecimal(amount), "Debit", "Payee", "Memo"));
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void balanceAddsIncomeAndSubtractsSpendingFromOpeningBalance() {
        BankAccount account = newAccount("11-11-11", new BigDecimal("3000"), OPENING_DATE);
        addTransaction(account, OPENING_DATE.plusDays(1), "4000");
        addTransaction(account, OPENING_DATE.plusDays(2), "-1000");

        assertMoney("6000", service.calculateAccountBalance(account));
    }

    @Test
    void balanceIgnoresTransactionsOnOrBeforeTheOpeningBalanceDate() {
        BankAccount account = newAccount("22-22-22", new BigDecimal("3000"), OPENING_DATE);
        addTransaction(account, OPENING_DATE.minusDays(1), "-500");
        addTransaction(account, OPENING_DATE, "-250");
        addTransaction(account, OPENING_DATE.plusDays(1), "100.55");

        assertMoney("3100.55", service.calculateAccountBalance(account));
    }

    @Test
    void balanceIgnoresOtherAccountsTransactions() {
        BankAccount account = newAccount("33-33-33", new BigDecimal("3000"), OPENING_DATE);
        BankAccount other = newAccount("44-44-44", new BigDecimal("50"), OPENING_DATE);
        addTransaction(other, OPENING_DATE.plusDays(1), "-999");

        assertMoney("3000", service.calculateAccountBalance(account));
    }

    @Test
    void balanceCountsEveryTransactionWhenThereIsNoOpeningDate() {
        BankAccount account = newAccount("55-55-55", new BigDecimal("100"), null);
        addTransaction(account, LocalDate.of(2020, 5, 1), "-40");
        addTransaction(account, LocalDate.of(2026, 5, 1), "10");

        assertMoney("70", service.calculateAccountBalance(account));
    }

    @Test
    void balanceTreatsMissingOpeningBalanceAsZero() {
        BankAccount account = newAccount("66-66-66", null, OPENING_DATE);
        addTransaction(account, OPENING_DATE.plusDays(1), "-20");

        assertMoney("-20", service.calculateAccountBalance(account));
    }

    @Test
    void overviewTotalsAllAccountsAndAddsUp() {
        BankAccount current = newAccount("77-77-77", new BigDecimal("3000"), OPENING_DATE);
        BankAccount savings = newAccount("88-88-88", new BigDecimal("500"), OPENING_DATE.plusMonths(1));
        addTransaction(current, OPENING_DATE.plusDays(1), "4000");
        addTransaction(current, OPENING_DATE.plusDays(2), "-1000");
        addTransaction(savings, OPENING_DATE, "-300");
        addTransaction(savings, OPENING_DATE.plusMonths(2), "200");

        Dictionary<String, BigDecimal> overview = service.getAccountOverview();

        assertMoney("3500", overview.get("startingBalance"));
        assertMoney("4200", overview.get("totalIncome"));
        assertMoney("1000", overview.get("totalSpending"));
        assertMoney("0", overview.get("netTransfers"));
        assertMoney("6700", overview.get("currentBalance"));
    }

    @Test
    void overviewIsAllZeroWithNoAccounts() {
        Dictionary<String, BigDecimal> overview = service.getAccountOverview();

        assertMoney("0", overview.get("startingBalance"));
        assertMoney("0", overview.get("totalIncome"));
        assertMoney("0", overview.get("totalSpending"));
        assertMoney("0", overview.get("netTransfers"));
        assertMoney("0", overview.get("currentBalance"));
    }
}
