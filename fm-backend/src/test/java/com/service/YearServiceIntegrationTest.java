package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.IsaKind;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.RecordBalanceRequest;
import com.dto.response.MonthSummaryResponse;
import com.dto.response.NetWorthChangeResponse;
import com.dto.response.YearAccountResponse;
import com.dto.response.YearDashboardResponse;
import com.dto.response.YearSegmentSpendingResponse;
import com.repository.AccountRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({YearService.class, DashboardService.class, FinanceManagerService.class, AccountService.class, TransferService.class,
        SegmentService.class, BudgetService.class, SettingsService.class})
class YearServiceIntegrationTest {

    private static final YearMonth TAX_YEAR = YearMonth.of(2026, 4);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    @Autowired private YearService yearService;
    @Autowired private DashboardService dashboardService;
    @Autowired private AccountService accountService;
    @Autowired private SegmentService segmentService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;

    private BankAccount current;

    @BeforeEach
    void setUp() throws FileNotFoundException {
        segmentService.ensureStartingSegments();
        current = account("Everyday account", BankAccountType.CURRENT, "1000.00", "2026-03-31");
        BankAccount savings = account("Rainy day savings", BankAccountType.SAVINGS, "0.00", "2026-03-31");
        BankAccount pension = account("Workplace pension", BankAccountType.PENSION, "9000.00", "2026-03-15");
        BankAccount loan = account("Student loan", BankAccountType.LOAN, "10000.00", "2026-03-31");
        BankAccount newIsa = account("New ISA", BankAccountType.SAVINGS, "100.00", "2026-08-01");
        newIsa.setIsaKind(IsaKind.CASH);
        accountRepository.save(newIsa);

        add(current, "2026-04-25", "2000.00", "Salary", TransactionType.INCOME);
        add(current, "2026-04-28", "-100.00", "Tithe", TransactionType.SPENDING);
        add(current, "2026-05-03", "-300.00", "Supermarket", TransactionType.SPENDING);
        add(current, "2026-05-10", "-500.00", "Savings", TransactionType.TRANSFER);
        add(savings, "2026-05-10", "500.00", "Savings", TransactionType.TRANSFER);
        add(current, "2026-12-05", "-50.00", "Supermarket", TransactionType.SPENDING);
        record(savings, "520.00", "2026-11-30");
        record(pension, "9600.00", "2026-10-31");
        record(loan, "9800.00", "2026-06-30");
    }

    private BankAccount account(String name, BankAccountType type, String opening, String date) {
        BankAccount account = new BankAccount(name, null, null, new BigDecimal(opening), LocalDate.parse(date));
        account.setAccountType(type);
        return accountRepository.save(account);
    }

    private void add(BankAccount account, String date, String amount, String segment, TransactionType type) {
        Transaction transaction = new Transaction(LocalDate.parse(date), account, new BigDecimal(amount), "Debit", "PAYEE", "");
        transaction.setSegment(segment);
        transaction.setType(type);
        transactionRepository.save(transaction);
    }

    private void record(BankAccount account, String balance, String date) throws FileNotFoundException {
        accountService.recordBalance(account.getId(), new RecordBalanceRequest(new BigDecimal(balance), LocalDate.parse(date)));
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private YearAccountResponse account(YearDashboardResponse year, String name) {
        return year.accounts().stream().filter(account -> account.name().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("No account " + name));
    }

    private BigDecimal balance(YearDashboardResponse year, String name, int monthIndex) {
        return account(year, name).balances().get(monthIndex);
    }

    @Test
    void eachMonthEndBalanceIsWorkedOutFromTheNearestBalanceKnown() {
        YearDashboardResponse year = yearService.getYear(TAX_YEAR, TODAY);

        assertEquals(9, year.monthsSoFar());
        assertMoney("1000.00", account(year, "Everyday account").startBalance());
        assertMoney("2900.00", balance(year, "Everyday account", 0));
        assertMoney("2100.00", balance(year, "Everyday account", 1));
        assertMoney("2050.00", balance(year, "Everyday account", 8));
        assertNull(balance(year, "Everyday account", 9));
        // June is nearer the opening balance; September is nearer the balance recorded in November.
        assertMoney("500.00", balance(year, "Rainy day savings", 2));
        assertMoney("520.00", balance(year, "Rainy day savings", 5));
        assertMoney("9000.00", account(year, "Workplace pension").startBalance());
        assertMoney("9600.00", balance(year, "Workplace pension", 6));
        assertMoney("-10000.00", account(year, "Student loan").startBalance());
        assertMoney("-9800.00", account(year, "Student loan").endBalance());
        assertTrue(account(year, "Student loan").owed());
    }

    @Test
    void monthsBeforeAnAccountsFirstBalanceAreLeftEmpty() {
        YearDashboardResponse year = yearService.getYear(TAX_YEAR, TODAY);

        YearAccountResponse isa = account(year, "New ISA");
        assertNull(isa.startBalance());
        assertNull(isa.balances().get(3));
        assertMoney("100.00", isa.balances().get(4));
        assertNull(isa.change());
    }

    @Test
    void theLatestNetWorthEqualsTheAccountsScreen() {
        YearDashboardResponse year = yearService.getYear(YearMonth.from(LocalDate.now()).minusMonths(2));

        assertMoney(accountService.getNetWorth().netWorth().toPlainString(), year.netWorthEnd());
    }

    @Test
    void theNetWorthChangeOnlyCountsAccountsKnownAtBothEndsAndWhatChangedItAddsUp() {
        YearDashboardResponse year = yearService.getYear(TAX_YEAR, TODAY);

        assertMoney("0.00", year.netWorthStart());
        assertMoney("2470.00", year.netWorthEnd());
        assertMoney("2370.00", year.netWorthChange());
        assertEquals(List.of(
                new NetWorthChangeResponse("Left over from your pay", new BigDecimal("1050.00")),
                new NetWorthChangeResponse("Moved into savings and ISAs", new BigDecimal("500.00")),
                new NetWorthChangeResponse("Student loan going down", new BigDecimal("200.00")),
                new NetWorthChangeResponse("Pension, interest and growth", new BigDecimal("620.00"))
        ).toString(), year.changes().stream()
                .map(change -> new NetWorthChangeResponse(change.label(), change.amount().setScale(2))).toList().toString());
    }

    @Test
    void everyYearlyTotalEqualsItsMonthScreensAddedTogether() {
        YearDashboardResponse year = yearService.getYear(TAX_YEAR, TODAY);

        BigDecimal takeHome = BigDecimal.ZERO;
        BigDecimal tithe = BigDecimal.ZERO;
        BigDecimal spending = BigDecimal.ZERO;
        BigDecimal saved = BigDecimal.ZERO;
        BigDecimal leftOver = BigDecimal.ZERO;
        for (int i = 0; i < year.monthsSoFar(); i++) {
            MonthSummaryResponse month = dashboardService.getMonth(TAX_YEAR.plusMonths(i)).summary();
            assertMoney(month.spending().toPlainString(), year.monthTotals().get(i).spending());
            takeHome = takeHome.add(month.takeHomePay());
            tithe = tithe.add(month.tithe());
            spending = spending.add(month.spending());
            saved = saved.add(month.saved());
            leftOver = leftOver.add(month.leftOver());
        }
        assertMoney(takeHome.toPlainString(), year.summary().takeHomePay());
        assertMoney(tithe.toPlainString(), year.summary().tithe());
        assertMoney(spending.toPlainString(), year.summary().spending());
        assertMoney(saved.toPlainString(), year.summary().saved());
        assertMoney(leftOver.toPlainString(), year.summary().leftOver());
        assertMoney("350.00", year.summary().spending());
        assertMoney("500.00", year.summary().saved());
    }

    @Test
    void spendingBySegmentHasEachMonthAndTheTotal() {
        YearDashboardResponse year = yearService.getYear(TAX_YEAR, TODAY);

        assertEquals(1, year.segments().size());
        YearSegmentSpendingResponse supermarket = year.segments().get(0);
        assertEquals("Supermarket", supermarket.segmentName());
        assertMoney("350.00", supermarket.total());
        assertNull(supermarket.months().get(0));
        assertMoney("300.00", supermarket.months().get(1));
        assertMoney("50.00", supermarket.months().get(8));
    }

    @Test
    void aYearNotStartedHasNoBalancesOrChanges() {
        YearDashboardResponse year = yearService.getYear(YearMonth.of(2027, 4), TODAY);

        assertEquals(0, year.monthsSoFar());
        assertNull(year.netWorthEnd());
        assertTrue(year.changes().isEmpty());
        assertTrue(account(year, "Everyday account").balances().stream().allMatch(balance -> balance == null));
    }

    @Test
    void aYearBeforeAnyDataHasNoChange() {
        YearDashboardResponse year = yearService.getYear(YearMonth.of(2024, 4), TODAY);

        assertEquals(12, year.monthsSoFar());
        assertNull(year.netWorthChange());
        assertNull(balance(year, "Everyday account", 11));
    }
}
