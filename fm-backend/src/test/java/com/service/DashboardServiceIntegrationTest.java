package com.service;

import com.dto.BankAccount;
import com.dto.BudgetPeriod;
import com.dto.SegmentBudget;
import com.dto.BankAccountType;
import com.dto.IsaKind;
import com.dto.Segment;
import com.dto.SegmentRole;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.SetBudgetRequest;
import com.dto.response.BudgetGroupResponse;
import com.dto.response.TransactionRowResponse;
import com.dto.response.MonthSummaryResponse;
import com.dto.response.MonthlyDashboardResponse;
import com.dto.response.SegmentBudgetLineResponse;
import com.repository.AccountRepository;
import com.repository.SegmentBudgetRepository;
import com.repository.SegmentRepository;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({DashboardService.class, SegmentService.class, BudgetService.class, SettingsService.class})
class DashboardServiceIntegrationTest {

    private static final YearMonth MARCH = YearMonth.of(2026, 3);

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private SegmentService segmentService;

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private SegmentBudgetRepository segmentBudgetRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private BankAccount current;
    private BankAccount savings;

    @BeforeEach
    void setUp() {
        segmentService.ensureStartingSegments();
        current = accountRepository.save(new BankAccount("Current", "11", "111", BigDecimal.ZERO, LocalDate.of(2026, 1, 1)));
        BankAccount savingsAccount = new BankAccount("Savings", "22", "222", BigDecimal.ZERO, LocalDate.of(2026, 1, 1));
        savingsAccount.setAccountType(BankAccountType.SAVINGS);
        savings = accountRepository.save(savingsAccount);
    }

    private Transaction add(BankAccount account, LocalDate date, String amount, String segment, TransactionType type) {
        Transaction transaction = new Transaction(date, account, new BigDecimal(amount), "Debit", "PAYEE", "");
        transaction.setSegment(segment);
        transaction.setType(type);
        return transactionRepository.save(transaction);
    }

    private Transaction add(String day, String amount, String segment, TransactionType type) {
        return add(current, LocalDate.parse(day), amount, segment, type);
    }

    private void budget(String segment, String amount, int month) throws FileNotFoundException {
        int id = segmentRepository.findByNameIgnoreCase(segment).orElseThrow().getId();
        budgetService.setBudget(id, new SetBudgetRequest(new BigDecimal(amount), YearMonth.of(2026, month)));
    }

    private SegmentBudgetLineResponse line(MonthlyDashboardResponse dashboard, String segment) {
        return dashboard.groups().stream()
                .flatMap(group -> group.segments().stream())
                .filter(line -> line.segmentName().equals(segment))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No line for " + segment));
    }

    private boolean hasLine(MonthlyDashboardResponse dashboard, String segment) {
        return dashboard.groups().stream().flatMap(group -> group.segments().stream())
                .anyMatch(line -> line.segmentName().equals(segment));
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void theMonthSummaryFollowsTheMoneyRules() {
        add("2026-03-01", "2500", "Salary", TransactionType.INCOME);
        add("2026-03-02", "100", "Other income", TransactionType.INCOME);
        add("2026-03-03", "-250", "Tithe", TransactionType.SPENDING);
        add("2026-03-04", "-300", "Supermarket", TransactionType.SPENDING);
        add("2026-03-05", "20", "Supermarket", TransactionType.SPENDING);
        add("2026-03-06", "50", "Repayments from others", TransactionType.INCOME);
        add("2026-03-07", "-500", "Savings", TransactionType.TRANSFER);
        add(savings, LocalDate.of(2026, 3, 7), "500", "Savings", TransactionType.TRANSFER);
        add("2026-03-08", "-400", "Credit card payment", TransactionType.TRANSFER);
        add("2026-02-28", "-999", "Supermarket", TransactionType.SPENDING);

        MonthSummaryResponse summary = dashboardService.getMonth(MARCH).summary();

        assertMoney("2500", summary.takeHomePay());
        assertMoney("100", summary.otherIncome());
        assertMoney("250", summary.tithe());
        assertMoney("2350", summary.availableIncome());
        assertMoney("230", summary.spending());
        assertMoney("500", summary.saved());
        assertMoney("1620", summary.leftOver());
        assertMoney("0.2", summary.savingsRate());
    }

    @Test
    void theOtherSideOfAMoveIntoAnIsaInvestmentsOrPensionIsntCountedAgain() {
        add("2026-03-01", "2000", "Salary", TransactionType.INCOME);
        add("2026-03-02", "-500", "Savings", TransactionType.TRANSFER);
        for (BankAccountType type : List.of(BankAccountType.SAVINGS, BankAccountType.INVESTMENTS, BankAccountType.PENSION)) {
            BankAccount holding = new BankAccount(type.name(), null, null, BigDecimal.ZERO, LocalDate.of(2026, 1, 1));
            holding.setAccountType(type);
            holding.setIsaKind(type == BankAccountType.SAVINGS ? IsaKind.CASH : null);
            add(accountRepository.save(holding), LocalDate.of(2026, 3, 2), "500", "Savings", TransactionType.TRANSFER);
        }

        assertMoney("500", dashboardService.getMonth(MARCH).summary().saved());
    }

    @Test
    void aMoveToSavingsFromACreditCardCountsAsSaved() {
        BankAccount card = new BankAccount("Card", null, null, BigDecimal.ZERO, LocalDate.of(2026, 1, 1));
        card.setAccountType(BankAccountType.CREDIT_CARD);
        add(accountRepository.save(card), LocalDate.of(2026, 3, 2), "-100", "Savings", TransactionType.TRANSFER);

        assertMoney("100", dashboardService.getMonth(MARCH).summary().saved());
    }

    @Test
    void movingMoneyBackOutOfSavingsReducesSaved() {
        add("2026-03-01", "2000", "Salary", TransactionType.INCOME);
        add("2026-03-02", "-500", "Savings", TransactionType.TRANSFER);
        add("2026-03-20", "200", "Savings", TransactionType.TRANSFER);

        MonthSummaryResponse summary = dashboardService.getMonth(MARCH).summary();

        assertMoney("300", summary.saved());
        assertMoney("0.15", summary.savingsRate());
    }

    @Test
    void thereIsNoSavingsRateWithoutTakeHomePay() {
        add("2026-03-02", "100", "Other income", TransactionType.INCOME);

        assertNull(dashboardService.getMonth(MARCH).summary().savingsRate());
    }

    @Test
    void anEmptyMonthIsAllZero() {
        MonthlyDashboardResponse dashboard = dashboardService.getMonth(MARCH);

        assertMoney("0", dashboard.summary().spending());
        assertMoney("0", dashboard.summary().leftOver());
        assertTrue(dashboard.groups().isEmpty());
        assertTrue(dashboard.uncategorised().isEmpty());
    }

    @Test
    void budgetsCarryOverWhatWasLeftAndWhatWasOverspent() throws FileNotFoundException {
        budget("Transport", "100", 1);
        add("2026-01-10", "-30", "Transport", TransactionType.SPENDING);
        add("2026-02-10", "-150", "Transport", TransactionType.SPENDING);
        add("2026-03-10", "-20", "Transport", TransactionType.SPENDING);

        SegmentBudgetLineResponse car = line(dashboardService.getMonth(MARCH), "Transport");

        assertMoney("20", car.actual());
        assertMoney("100", car.budget());
        assertMoney("20", car.carriedOver());
    }

    @Test
    void aChangedBudgetUsesEachMonthsOwnAmount() throws FileNotFoundException {
        budget("Supermarket", "300", 1);
        budget("Supermarket", "250", 3);
        add("2026-01-10", "-280", "Supermarket", TransactionType.SPENDING);
        add("2026-02-10", "-310", "Supermarket", TransactionType.SPENDING);

        SegmentBudgetLineResponse supermarket = line(dashboardService.getMonth(MARCH), "Supermarket");

        assertMoney("250", supermarket.budget());
        assertMoney("10", supermarket.carriedOver());
        assertMoney("0", supermarket.actual());
    }

    @Test
    void aZeroBudgetStopsBudgetingAndClearsTheCarryOver() throws FileNotFoundException {
        budget("Leisure", "50", 1);
        budget("Leisure", "0", 2);
        budget("Leisure", "40", 3);
        add("2026-02-10", "-80", "Leisure", TransactionType.SPENDING);

        SegmentBudgetLineResponse hobbies = line(dashboardService.getMonth(MARCH), "Leisure");
        MonthlyDashboardResponse february = dashboardService.getMonth(YearMonth.of(2026, 2));

        assertMoney("40", hobbies.budget());
        assertMoney("0", hobbies.carriedOver());
        assertNull(line(february, "Leisure").budget());
        assertMoney("80", line(february, "Leisure").actual());
    }

    @Test
    void aBudgetThatStartsLaterIsNotShownYet() throws FileNotFoundException {
        budget("Transport", "100", 4);

        assertFalse(hasLine(dashboardService.getMonth(MARCH), "Transport"));
    }

    @Test
    void titheAndSavingsHaveTheirOwnLinesAndIncomeIsLeftOutOfTheBudgetTable() throws FileNotFoundException {
        budget("Tithe", "250", 3);
        add("2026-03-01", "2500", "Salary", TransactionType.INCOME);
        add("2026-03-03", "-250", "Tithe", TransactionType.SPENDING);
        add("2026-03-07", "-500", "Savings", TransactionType.TRANSFER);
        add(savings, LocalDate.of(2026, 3, 7), "500", "Savings", TransactionType.TRANSFER);
        add("2026-03-08", "-40", "Bills", TransactionType.SPENDING);

        MonthlyDashboardResponse dashboard = dashboardService.getMonth(MARCH);

        assertEquals(List.of("Giving", "Essentials", "Savings"), dashboard.groups().stream().map(BudgetGroupResponse::groupName).toList());
        assertMoney("250", line(dashboard, "Tithe").actual());
        assertMoney("500", line(dashboard, "Savings").actual());
        assertMoney("40", line(dashboard, "Bills").actual());
        assertNull(line(dashboard, "Bills").budget());
        assertFalse(hasLine(dashboard, "Salary"));
    }

    @Test
    void uncategorisedTransactionsAreListedAndTheirSpendingShownLast() {
        add("2026-03-09", "-15", "Undefined", TransactionType.SPENDING);
        add("2026-03-02", "-5", "Undefined", TransactionType.SPENDING);
        add("2026-03-04", "-100", "Undefined", TransactionType.TRANSFER);
        add("2026-02-20", "-7", "Undefined", TransactionType.SPENDING);
        add("2026-03-05", "-30", "Supermarket", TransactionType.SPENDING);

        MonthlyDashboardResponse dashboard = dashboardService.getMonth(MARCH);

        assertEquals(List.of(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 4), LocalDate.of(2026, 3, 9)),
                dashboard.uncategorised().stream().map(TransactionRowResponse::date).toList());
        assertEquals("Current", dashboard.uncategorised().get(0).accountName());
        assertEquals(TransactionType.TRANSFER, dashboard.uncategorised().get(1).type());
        BudgetGroupResponse last = dashboard.groups().get(dashboard.groups().size() - 1);
        assertEquals("Ungrouped", last.groupName());
        SegmentBudgetLineResponse uncategorised = last.segments().get(last.segments().size() - 1);
        assertEquals("Uncategorised", uncategorised.segmentName());
        assertNull(uncategorised.segmentId());
        assertMoney("20", uncategorised.actual());
    }

    @Test
    void theBudgetLinesAlwaysAddUpToSpendingTitheAndSaved() {
        add("2026-03-01", "2500", "Salary", TransactionType.INCOME);
        add("2026-03-02", "40", "Other income", TransactionType.SPENDING);
        add("2026-03-03", "-250", "Tithe", TransactionType.SPENDING);
        add("2026-03-04", "-10", "Leisure", TransactionType.SPENDING);
        add("2026-03-05", "30", "Leisure", TransactionType.SPENDING);
        add("2026-03-06", "50", "Repayments from others", TransactionType.INCOME);
        add("2026-03-07", "-500", "Savings", TransactionType.TRANSFER);
        add("2026-03-08", "-12", "Undefined", TransactionType.SPENDING);
        Transaction refund = new Transaction(LocalDate.of(2026, 3, 9), current, new BigDecimal("15"), "Card Purchase", "SHOP", "");
        refund.setSegment("Supermarket");
        transactionRepository.save(refund);

        MonthlyDashboardResponse dashboard = dashboardService.getMonth(MARCH);

        BigDecimal lineTotal = dashboard.groups().stream()
                .flatMap(group -> group.segments().stream())
                .map(SegmentBudgetLineResponse::actual)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        MonthSummaryResponse summary = dashboard.summary();
        assertMoney(summary.spending().add(summary.tithe()).add(summary.saved()).toPlainString(), lineTotal);
        assertMoney("-113", summary.spending());
        assertMoney("-40", line(dashboard, "Other income").actual());
        assertMoney("-20", line(dashboard, "Leisure").actual());
        assertMoney("-50", line(dashboard, "Repayments from others").actual());
        assertMoney("-15", line(dashboard, "Supermarket").actual());
    }

    @Test
    void aTransferInTheGivingGroupIsNotTithe() {
        add("2026-03-03", "-250", "Tithe", TransactionType.TRANSFER);

        assertMoney("0", dashboardService.getMonth(MARCH).summary().tithe());
    }

    @Test
    void savingsAndCardPaymentsNotTypedAsTransfersAreListedForChecking() {
        Transaction savingsAsSpending = add("2026-03-02", "-500", "Savings", TransactionType.SPENDING);
        Transaction cardAsSpending = add("2026-03-01", "-300", "Credit card payment", TransactionType.SPENDING);
        add("2026-03-03", "-200", "Investments", TransactionType.TRANSFER);
        add("2026-03-04", "-40", "Supermarket", TransactionType.SPENDING);

        MonthlyDashboardResponse dashboard = dashboardService.getMonth(MARCH);

        assertEquals(List.of(cardAsSpending.getId(), savingsAsSpending.getId()),
                dashboard.typeChecks().stream().map(TransactionRowResponse::id).toList());
        assertMoney("840", dashboard.summary().spending());
        assertMoney("200", dashboard.summary().saved());
    }

    private int segmentId(String name) {
        return segmentRepository.findByNameIgnoreCase(name).orElseThrow().getId();
    }

    @Test
    void renamingSalaryKeepsItAsTakeHomePay() throws FileNotFoundException {
        add("2026-03-01", "2500", "Salary", TransactionType.INCOME);
        add("2026-03-07", "-500", "Savings", TransactionType.TRANSFER);

        segmentService.renameSegment(segmentId("Salary"), "Pay");
        segmentService.renameSegment(segmentId("Savings"), "Rainy day pot");

        MonthSummaryResponse summary = dashboardService.getMonth(MARCH).summary();
        assertMoney("2500", summary.takeHomePay());
        assertMoney("500", summary.saved());
        assertMoney("0.2", summary.savingsRate());
    }

    @Test
    void aSegmentWithTheSavingsRoleCountsAsSavedWhateverItsGroup() throws FileNotFoundException {
        Segment deposit = segmentService.getOrCreateSegment("House deposit");
        segmentService.setSegmentRole(deposit.getId(), SegmentRole.SAVINGS);
        add("2026-03-07", "-300", "House deposit", TransactionType.TRANSFER);

        MonthlyDashboardResponse dashboard = dashboardService.getMonth(MARCH);

        assertMoney("300", dashboard.summary().saved());
        assertEquals(SegmentRole.SAVINGS, line(dashboard, "House deposit").role());
    }

    @Test
    void changingARoleChangesTheTotals() throws FileNotFoundException {
        add("2026-03-02", "400", "Other income", TransactionType.INCOME);
        add("2026-03-03", "-60", "Bills", TransactionType.SPENDING);

        segmentService.setSegmentRole(segmentId("Other income"), SegmentRole.TAKE_HOME_PAY);
        segmentService.setSegmentRole(segmentId("Bills"), SegmentRole.GIVING);

        MonthSummaryResponse summary = dashboardService.getMonth(MARCH).summary();
        assertMoney("400", summary.takeHomePay());
        assertMoney("0", summary.otherIncome());
        assertMoney("60", summary.tithe());
        assertMoney("0", summary.spending());
    }

    @Test
    void incomeSegmentsAreNeverBudgetLinesWhateverTheirGroup() throws FileNotFoundException {
        segmentService.setSegmentGroup(segmentId("Salary"),
                segmentService.getGroups().stream().filter(g -> g.getName().equals("Essentials")).findFirst().orElseThrow().getId());
        budget("Salary", "100", 3);
        add("2026-03-01", "2500", "Salary", TransactionType.INCOME);

        assertFalse(hasLine(dashboardService.getMonth(MARCH), "Salary"));
    }

    @Test
    void aTransferOnlySegmentNotTypedAsATransferIsListedForChecking() throws FileNotFoundException {
        Segment loan = segmentService.getOrCreateSegment("Loan to sister");
        segmentService.setSegmentRole(loan.getId(), SegmentRole.TRANSFER_ONLY);
        Transaction mistyped = add("2026-03-05", "-200", "Loan to sister", TransactionType.SPENDING);
        add("2026-03-06", "-100", "Loan to sister", TransactionType.TRANSFER);

        MonthlyDashboardResponse dashboard = dashboardService.getMonth(MARCH);

        assertEquals(List.of(mistyped.getId()), dashboard.typeChecks().stream().map(TransactionRowResponse::id).toList());
        assertMoney("200", dashboard.summary().spending());
    }

    @Test
    void aSegmentNotYetGivenARoleUsesTheRoleItsNameSuggests() {
        Segment salary = segmentRepository.findByNameIgnoreCase("Salary").orElseThrow();
        salary.setRole(null);
        segmentRepository.save(salary);
        add("2026-03-01", "2500", "Salary", TransactionType.INCOME);

        MonthSummaryResponse summary = dashboardService.getMonth(MARCH).summary();

        assertMoney("2500", summary.takeHomePay());
        assertMoney("0", summary.otherIncome());
    }

    @Test
    void moneyOutOnARepaymentSegmentCountsAsSpending() {
        add("2026-03-06", "-30", "Repayments from others", TransactionType.SPENDING);
        add("2026-03-07", "50", "Repayments from others", TransactionType.INCOME);

        assertMoney("-20", dashboardService.getMonth(MARCH).summary().spending());
    }

    @Test
    void changingARoleRecalculatesEarlierMonthsAndCarryOver() throws FileNotFoundException {
        Segment pot = segmentService.getOrCreateSegment("Holiday pot");
        budget("Holiday pot", "100", 1);
        add("2026-01-10", "-100", "Holiday pot", TransactionType.TRANSFER);
        add("2026-02-10", "-100", "Holiday pot", TransactionType.TRANSFER);
        assertMoney("200", line(dashboardService.getMonth(MARCH), "Holiday pot").carriedOver());

        segmentService.setSegmentRole(pot.getId(), SegmentRole.SAVINGS);

        assertMoney("0", line(dashboardService.getMonth(MARCH), "Holiday pot").carriedOver());
        assertMoney("100", dashboardService.getMonth(YearMonth.of(2026, 1)).summary().saved());
    }

    @Test
    void mergingGroceriesIntoFoodLeavesEveryMonthlyTotalUnchanged() throws FileNotFoundException {
        Segment groceries = segmentService.getOrCreateSegment("Groceries");
        Segment food = segmentService.getOrCreateSegment("Food");
        budget("Groceries", "200", 1);
        budget("Food", "100", 2);
        add("2026-01-05", "-180", "Groceries", TransactionType.SPENDING);
        add("2026-02-05", "-90", "Food", TransactionType.SPENDING);
        add("2026-02-06", "-150", "Groceries", TransactionType.SPENDING);
        add("2026-03-05", "-60", "Groceries", TransactionType.SPENDING);
        add("2026-03-06", "12", "Food", TransactionType.SPENDING);
        List<YearMonth> months = List.of(YearMonth.of(2026, 1), YearMonth.of(2026, 2), MARCH);
        List<MonthSummaryResponse> before = months.stream().map(month -> dashboardService.getMonth(month).summary()).toList();
        List<BigDecimal> lineTotalsBefore = months.stream().map(this::lineTotal).toList();

        segmentService.mergeSegment(groceries.getId(), food.getId());

        for (int i = 0; i < months.size(); i++) {
            MonthSummaryResponse after = dashboardService.getMonth(months.get(i)).summary();
            assertMoney(before.get(i).spending().toPlainString(), after.spending());
            assertMoney(before.get(i).leftOver().toPlainString(), after.leftOver());
            assertMoney(lineTotalsBefore.get(i).toPlainString(), lineTotal(months.get(i)));
        }
        SegmentBudgetLineResponse march = line(dashboardService.getMonth(MARCH), "Food");
        assertMoney("48", march.actual());
        assertMoney("300", march.budget());
        assertMoney("80", march.carriedOver());
        assertFalse(hasLine(dashboardService.getMonth(MARCH), "Groceries"));
    }

    private BigDecimal lineTotal(YearMonth month) {
        return dashboardService.getMonth(month).groups().stream()
                .flatMap(group -> group.segments().stream())
                .map(SegmentBudgetLineResponse::actual)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void theUsersOwnUngroupedSegmentsAreShownUnderUngrouped() {
        segmentService.getOrCreateSegment("Dog");
        add("2026-03-05", "-60", "Dog", TransactionType.SPENDING);

        MonthlyDashboardResponse dashboard = dashboardService.getMonth(MARCH);

        BudgetGroupResponse ungrouped = dashboard.groups().get(dashboard.groups().size() - 1);
        assertEquals("Ungrouped", ungrouped.groupName());
        assertNull(ungrouped.groupId());
        assertMoney("60", line(dashboard, "Dog").actual());
    }

    @Test
    void aYearlyBudgetsTwelveMonthsAddUpToTheYearlyAmountExactly() {
        Segment holidays = segmentRepository.findByNameIgnoreCase("Holidays").orElseThrow();
        SegmentBudget yearly = new SegmentBudget(holidays, new BigDecimal("83.33"), LocalDate.of(2026, 1, 1));
        yearly.setAmount(new BigDecimal("83.33"), new BigDecimal("1000.00"), BudgetPeriod.YEAR);
        segmentBudgetRepository.save(yearly);

        BigDecimal year = BigDecimal.ZERO;
        for (int month = 1; month <= 12; month++) {
            BigDecimal budget = line(dashboardService.getMonth(YearMonth.of(2026, month)), "Holidays").budget();
            assertTrue(budget.compareTo(new BigDecimal("83.33")) == 0 || budget.compareTo(new BigDecimal("83.34")) == 0);
            year = year.add(budget);
        }

        assertMoney("1000.00", year);
        assertMoney(line(dashboardService.getMonth(YearMonth.of(2026, 1)), "Holidays").budget().toPlainString(),
                line(dashboardService.getMonth(YearMonth.of(2027, 1)), "Holidays").budget());
    }
}
