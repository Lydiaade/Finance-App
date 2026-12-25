package com.service;

import com.dto.AccountBalance;
import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.Transaction;
import com.dto.request.RecordBalanceRequest;
import com.dto.response.AccountSummaryResponse;
import com.dto.response.NetWorthResponse;
import com.repository.AccountBalanceRepository;
import com.repository.AccountRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({AccountService.class, FinanceManagerService.class, TransferService.class})
class BalanceHistoryIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private FinanceManagerService financeManagerService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AccountBalanceRepository accountBalanceRepository;

    private BankAccount account(String name, BankAccountType type, String opening, LocalDate openingDate) {
        BankAccount account = new BankAccount(name, null, null, new BigDecimal(opening), openingDate);
        account.setAccountType(type);
        return accountRepository.save(account);
    }

    private void spend(BankAccount account, String date, String amount) {
        transactionRepository.save(new Transaction(LocalDate.parse(date), account, new BigDecimal(amount), "Debit", "SHOP", ""));
    }

    private AccountBalance record(BankAccount account, String balance, String date) throws FileNotFoundException {
        return accountService.recordBalance(account.getId(), new RecordBalanceRequest(new BigDecimal(balance), LocalDate.parse(date)));
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void aRecordedBalanceIsWorkedOutFromWithOnlyLaterTransactionsAdded() throws FileNotFoundException {
        BankAccount current = account("Current", BankAccountType.CURRENT, "1000.00", LocalDate.of(2026, 1, 1));
        spend(current, "2026-02-01", "-100.00");
        record(current, "2500.00", "2026-03-01");
        spend(current, "2026-03-01", "-999.00");
        spend(current, "2026-03-02", "-40.00");

        assertMoney("2460.00", financeManagerService.calculateAccountBalance(current));
        AccountSummaryResponse summary = accountService.getAccountSummaries().get(0);
        assertMoney("2500.00", summary.balanceFrom());
        assertEquals(LocalDate.of(2026, 3, 1), summary.balanceFromDate());
    }

    @Test
    void theOpeningBalanceWinsWhenItIsNewerAndARecordedOneWinsOnTheSameDate() throws FileNotFoundException {
        BankAccount newerOpening = account("A", BankAccountType.SAVINGS, "300.00", LocalDate.of(2026, 5, 1));
        record(newerOpening, "100.00", "2026-04-01");
        BankAccount sameDay = account("B", BankAccountType.SAVINGS, "300.00", LocalDate.of(2026, 5, 1));
        record(sameDay, "100.00", "2026-05-01");

        assertMoney("300.00", financeManagerService.calculateAccountBalance(newerOpening));
        assertMoney("100.00", financeManagerService.calculateAccountBalance(sameDay));
    }

    @Test
    void historyIsKeptNewestFirstAndDeletingTheLatestFallsBackToTheOneBefore() throws FileNotFoundException {
        BankAccount pension = account("Pension", BankAccountType.PENSION, "0", LocalDate.of(2025, 1, 1));
        record(pension, "11000.00", "2026-06-01");
        AccountBalance latest = record(pension, "12300.00", "2026-12-01");
        record(pension, "11500.00", "2026-09-01");

        List<AccountBalance> history = accountService.getBalanceHistory(pension.getId());
        assertEquals(List.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 9, 1), LocalDate.of(2026, 6, 1)),
                history.stream().map(AccountBalance::getBalanceDate).toList());
        assertMoney("12300.00", financeManagerService.calculateAccountBalance(pension));

        accountService.deleteBalance(pension.getId(), latest.getId());

        assertMoney("11500.00", financeManagerService.calculateAccountBalance(pension));
    }

    @Test
    void aBalanceCanOnlyBeDeletedFromItsOwnAccount() throws FileNotFoundException {
        BankAccount mine = account("Mine", BankAccountType.SAVINGS, "0", LocalDate.of(2025, 1, 1));
        BankAccount other = account("Other", BankAccountType.SAVINGS, "0", LocalDate.of(2025, 1, 1));
        AccountBalance balance = record(mine, "50.00", "2026-01-01");

        assertThrows(FileNotFoundException.class, () -> accountService.deleteBalance(other.getId(), balance.getId()));
        assertTrue(accountBalanceRepository.findById(balance.getId()).isPresent());
    }

    @Test
    void aBalanceNeedsAnAmountAndAPastDate() {
        BankAccount pot = account("Pot", BankAccountType.SAVINGS, "0", LocalDate.of(2025, 1, 1));

        assertEquals("Enter the balance, or 0", assertThrows(IllegalArgumentException.class,
                () -> accountService.recordBalance(pot.getId(), new RecordBalanceRequest(null, LocalDate.now()))).getMessage());
        assertEquals("Choose the date of the balance", assertThrows(IllegalArgumentException.class,
                () -> accountService.recordBalance(pot.getId(), new RecordBalanceRequest(BigDecimal.ONE, null))).getMessage());
        assertEquals("The balance date can't be in the future", assertThrows(IllegalArgumentException.class,
                () -> accountService.recordBalance(pot.getId(), new RecordBalanceRequest(BigDecimal.ONE, LocalDate.now().plusDays(1)))).getMessage());
        assertThrows(IllegalArgumentException.class,
                () -> accountService.recordBalance(pot.getId(), new RecordBalanceRequest(new BigDecimal("2000000000"), LocalDate.now())));
        assertThrows(FileNotFoundException.class,
                () -> accountService.recordBalance(9999, new RecordBalanceRequest(BigDecimal.ONE, LocalDate.now())));
    }

    @Test
    void netWorthIsEveryBalanceWithLoansAndCardBalancesTakenOff() throws FileNotFoundException {
        account("Current", BankAccountType.CURRENT, "1842.16", LocalDate.of(2026, 12, 1));
        account("Card", BankAccountType.CREDIT_CARD, "-312.40", LocalDate.of(2026, 12, 1));
        account("Savings", BankAccountType.SAVINGS, "4200.00", LocalDate.of(2026, 12, 1));
        account("Student loan", BankAccountType.LOAN, "24100.00", LocalDate.of(2026, 12, 1));
        BankAccount pension = account("Pension", BankAccountType.PENSION, "0", LocalDate.of(2025, 1, 1));
        record(pension, "12300.00", "2026-12-01");

        NetWorthResponse netWorth = accountService.getNetWorth();
        List<AccountSummaryResponse> summaries = accountService.getAccountSummaries();

        assertMoney("-6070.24", netWorth.netWorth());
        assertEquals(5, netWorth.accountCount());
        assertMoney("-24100.00", summaries.get(3).balance());
        assertMoney(netWorth.netWorth().toPlainString(),
                summaries.stream().map(AccountSummaryResponse::balance).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void deletingAnAccountDeletesItsBalances() throws FileNotFoundException {
        BankAccount pot = account("Pot", BankAccountType.SAVINGS, "0", LocalDate.of(2025, 1, 1));
        record(pot, "10.00", "2026-01-01");

        accountService.deleteAccount(pot.getId());

        assertTrue(accountBalanceRepository.findAll().isEmpty());
    }

    @Test
    void aLoanEnteredWithoutTheMinusIsOwedAndRepaymentsReduceIt() throws FileNotFoundException {
        BankAccount loan = account("Student loan", BankAccountType.LOAN, "24100.00", LocalDate.of(2026, 1, 1));
        transactionRepository.save(new Transaction(LocalDate.of(2026, 2, 1), loan, new BigDecimal("200.00"), "Payment", "REPAYMENT", ""));

        assertMoney("-23900.00", financeManagerService.calculateAccountBalance(loan));
        assertMoney("-23900.00", accountService.getNetWorth().netWorth());
        assertMoney("-23900.00", accountService.getAccountBalance(loan.getId()).currentBalance());
    }

    @Test
    void theBalanceEndpointReportsTheBalanceItsWorkedOutFrom() throws FileNotFoundException {
        BankAccount pot = account("Pot", BankAccountType.SAVINGS, "100.00", LocalDate.of(2026, 1, 1));
        record(pot, "450.00", "2026-06-01");

        assertMoney("450.00", accountService.getAccountBalance(pot.getId()).openingBalance());
        assertEquals(LocalDate.of(2026, 6, 1), accountService.getAccountBalance(pot.getId()).openingBalanceDate());
    }

    @Test
    void changingTheOpeningBalanceIsRefusedWhenANewerBalanceWouldHideIt() throws FileNotFoundException {
        BankAccount pot = account("Pot", BankAccountType.SAVINGS, "100.00", LocalDate.of(2026, 1, 1));
        record(pot, "450.00", "2026-06-01");

        assertThrows(IllegalArgumentException.class,
                () -> accountService.updateAccountBalance(pot.getId(), new BigDecimal("500.00"), LocalDate.of(2026, 6, 1)));
        accountService.updateAccountBalance(pot.getId(), new BigDecimal("500.00"), LocalDate.of(2026, 7, 1));

        assertMoney("500.00", financeManagerService.calculateAccountBalance(pot));
    }
}
