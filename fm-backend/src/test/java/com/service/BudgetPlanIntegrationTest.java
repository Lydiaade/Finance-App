package com.service;

import com.dto.BankAccount;
import com.dto.BudgetPeriod;
import com.dto.Segment;
import com.dto.SegmentRole;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.SaveBudgetsRequest;
import com.dto.request.SetBudgetRequest;
import com.dto.response.BudgetPlanResponse;
import com.dto.response.SegmentBudgetLineResponse;
import com.repository.AccountRepository;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({BudgetPlanService.class, DashboardService.class, SettingsService.class, SegmentService.class, BudgetService.class})
class BudgetPlanIntegrationTest {

    private static final YearMonth THIS_MONTH = YearMonth.now();

    @Autowired
    private BudgetPlanService budgetPlanService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private SegmentService segmentService;

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private SettingsService settingsService;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private BankAccount account;

    @BeforeEach
    void setUp() {
        segmentService.ensureStartingSegments();
        account = accountRepository.save(new BankAccount("Current", "11", "111", BigDecimal.ZERO, LocalDate.of(2000, 1, 1)));
    }

    private int id(String segment) {
        return segmentRepository.findByNameIgnoreCase(segment).orElseThrow().getId();
    }

    private void spend(YearMonth month, String amount, String segment, TransactionType type) {
        Transaction transaction = new Transaction(month.atDay(5), account, new BigDecimal(amount), "Debit", "PAYEE", "");
        transaction.setSegment(segment);
        transaction.setType(type);
        transactionRepository.save(transaction);
    }

    private BudgetPlanResponse.Line line(BudgetPlanResponse plan, String segment) {
        return plan.lines().stream().filter(line -> line.segmentName().equals(segment)).findFirst()
                .orElseThrow(() -> new AssertionError("No line for " + segment));
    }

    private SaveBudgetsRequest.Entry entry(String segment, String amount, BudgetPeriod period) {
        return new SaveBudgetsRequest.Entry(id(segment), new BigDecimal(amount), period);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void averagesCoverTheLastThreeFullMonthsOnly() {
        spend(THIS_MONTH.minusMonths(1), "-90", "Supermarket", TransactionType.SPENDING);
        spend(THIS_MONTH.minusMonths(2), "-60", "Supermarket", TransactionType.SPENDING);
        spend(THIS_MONTH.minusMonths(3), "-30", "Supermarket", TransactionType.SPENDING);
        spend(THIS_MONTH, "-1000", "Supermarket", TransactionType.SPENDING);
        spend(THIS_MONTH.minusMonths(4), "-999", "Supermarket", TransactionType.SPENDING);
        spend(THIS_MONTH.minusMonths(1), "3000", "Salary", TransactionType.INCOME);
        spend(THIS_MONTH.minusMonths(2), "-300", "Tithe", TransactionType.SPENDING);

        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertMoney("60", line(plan, "Supermarket").averageLastThreeMonths());
        assertMoney("0", line(plan, "Transport").averageLastThreeMonths());
        assertMoney("900", plan.availableIncomeAverage());
    }

    @Test
    void thePlanListsActiveSpendingSegmentsInGroupOrderWithSavingsAsTheTarget() throws FileNotFoundException {
        segmentService.setArchived(id("Holidays"), true);
        spend(THIS_MONTH.minusMonths(1), "-500", "Savings", TransactionType.TRANSFER);

        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertEquals(List.of("Bills", "Home and learning", "Supermarket", "Transport", "Eating out", "Leisure", "Personal care", "Shopping", "Other"),
                plan.lines().stream().map(BudgetPlanResponse.Line::segmentName).toList());
        assertEquals("Savings", plan.savingsTarget().segmentName());
        assertMoney("166.67", plan.savingsTarget().averageLastThreeMonths());
        assertTrue(plan.carryOverBudgets());
    }

    @Test
    void anotherSavingsSegmentIsTheTargetWhenNoneIsCalledSavings() throws FileNotFoundException {
        segmentService.renameSegment(id("Savings"), "Rainy day pot");

        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertEquals("Rainy day pot", plan.savingsTarget().segmentName());
    }

    @Test
    void theBudgetShownIsTheOneInForceFromTheChosenMonth() throws FileNotFoundException {
        budgetService.setBudget(id("Supermarket"), new SetBudgetRequest(new BigDecimal("200"), THIS_MONTH.minusMonths(2)));

        assertMoney("200", line(budgetPlanService.getPlan(THIS_MONTH), "Supermarket").monthlyAmount());
        assertNull(line(budgetPlanService.getPlan(THIS_MONTH.minusMonths(3)), "Supermarket").monthlyAmount());
    }

    @Test
    void severalBudgetsAreSavedFromAChosenMonthAndEarlierMonthsDontChange() throws FileNotFoundException {
        YearMonth earlier = THIS_MONTH.minusMonths(1);
        budgetService.setBudget(id("Supermarket"), new SetBudgetRequest(new BigDecimal("150"), earlier));
        spend(earlier, "-100", "Supermarket", TransactionType.SPENDING);
        SegmentBudgetLineResponse before = dashboardLine(earlier, "Supermarket");

        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null, List.of(
                entry("Supermarket", "220", BudgetPeriod.MONTH),
                entry("Transport", "160", null),
                entry("Holidays", "1000", BudgetPeriod.YEAR),
                entry("Savings", "500", BudgetPeriod.MONTH))));
        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertMoney("220", line(plan, "Supermarket").monthlyAmount());
        assertMoney("160", line(plan, "Transport").monthlyAmount());
        assertEquals(BudgetPeriod.MONTH, line(plan, "Transport").period());
        BudgetPlanResponse.Line holidays = line(plan, "Holidays");
        assertMoney("83.33", holidays.monthlyAmount());
        assertMoney("1000", holidays.enteredAmount());
        assertEquals(BudgetPeriod.YEAR, holidays.period());
        assertMoney("500", plan.savingsTarget().monthlyAmount());

        SegmentBudgetLineResponse after = dashboardLine(earlier, "Supermarket");
        assertMoney(before.budget().toPlainString(), after.budget());
        assertMoney("150", after.budget());
        assertMoney("150", line(budgetPlanService.getPlan(earlier), "Supermarket").monthlyAmount());
        assertMoney("220", dashboardLine(THIS_MONTH, "Supermarket").budget());
    }

    private SegmentBudgetLineResponse dashboardLine(YearMonth month, String segment) {
        return dashboardService.getMonth(month).groups().stream().flatMap(group -> group.segments().stream())
                .filter(line -> line.segmentName().equals(segment)).findFirst().orElseThrow();
    }

    @Test
    void savingTheSameMonthAgainReplacesItsBudgets() {
        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null, List.of(entry("Transport", "1200", BudgetPeriod.YEAR))));
        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null, List.of(entry("Transport", "90", BudgetPeriod.MONTH))));
        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertMoney("90", line(plan, "Transport").monthlyAmount());
        assertEquals(BudgetPeriod.MONTH, line(plan, "Transport").period());
        assertEquals(1, budgetService.getBudgets().size());
    }

    @Test
    void aZeroBudgetStopsBudgetingFromThatMonth() {
        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH.minusMonths(1), null, List.of(entry("Transport", "100", null))));

        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null, List.of(entry("Transport", "0", null))));
        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertNull(line(plan, "Transport").monthlyAmount());
        assertMoney("100", line(budgetPlanService.getPlan(THIS_MONTH.minusMonths(1)), "Transport").monthlyAmount());
    }

    @Test
    void oneInvalidBudgetMeansNothingIsSaved() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, false, List.of(
                        entry("Supermarket", "220", null),
                        entry("Transport", "-5", null)))));

        assertEquals("The budget for Transport must be £0 or more", exception.getMessage());
        assertTrue(budgetService.getBudgets().isEmpty());
        assertTrue(settingsService.getSettings().isCarryOverBudgets());
    }

    @Test
    void invalidRequestsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> budgetPlanService.save(new SaveBudgetsRequest(null, null, List.of())));
        assertThrows(IllegalArgumentException.class, () -> budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null,
                List.of(new SaveBudgetsRequest.Entry(999999, BigDecimal.TEN, null)))));
        assertThrows(IllegalArgumentException.class, () -> budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null,
                List.of(entry("Transport", "10", null), entry("Transport", "20", null)))));
        assertThrows(IllegalArgumentException.class, () -> budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null,
                List.of(new SaveBudgetsRequest.Entry(id("Transport"), null, null)))));
        assertThrows(IllegalArgumentException.class, () -> budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null,
                List.of(entry("Transport", "13000000000", BudgetPeriod.YEAR)))));
    }

    @Test
    void turningCarryOverOffIsRememberedAndEachMonthStandsAlone() {
        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH.minusMonths(1), null, List.of(entry("Transport", "100", null))));
        assertMoney("100", dashboardLine(THIS_MONTH, "Transport").carriedOver());

        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, false, List.of()));
        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertFalse(plan.carryOverBudgets());
        assertMoney("0", dashboardLine(THIS_MONTH, "Transport").carriedOver());

        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, null, List.of()));
        assertFalse(settingsService.getSettings().isCarryOverBudgets());

        budgetPlanService.save(new SaveBudgetsRequest(THIS_MONTH, true, List.of()));
        assertMoney("100", dashboardLine(THIS_MONTH, "Transport").carriedOver());
    }

    @Test
    void aSavingsSegmentNotYetGivenARoleIsStillTheTarget() {
        Segment savings = segmentRepository.findByNameIgnoreCase("Savings").orElseThrow();
        savings.setRole(null);
        segmentRepository.save(savings);

        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertEquals("Savings", plan.savingsTarget().segmentName());
        assertTrue(plan.lines().stream().noneMatch(line -> line.segmentName().equals("Savings")));
    }

    @Test
    void budgetsSavedBeforePeriodsExistedReadAsMonthly() throws FileNotFoundException {
        budgetService.setBudget(id("Transport"), new SetBudgetRequest(new BigDecimal("75"), THIS_MONTH));

        BudgetPlanResponse.Line transport = line(budgetPlanService.getPlan(THIS_MONTH), "Transport");

        assertMoney("75", transport.enteredAmount());
        assertEquals(BudgetPeriod.MONTH, transport.period());
    }

    @Test
    void segmentsWithOtherRolesArentListedForBudgets() throws FileNotFoundException {
        Segment dog = segmentService.getOrCreateSegment("Dog");
        segmentService.setSegmentRole(dog.getId(), SegmentRole.REPAYMENT);

        BudgetPlanResponse plan = budgetPlanService.getPlan(THIS_MONTH);

        assertTrue(plan.lines().stream().noneMatch(line -> List.of("Dog", "Tithe", "Salary", "Savings", "Credit card payment").contains(line.segmentName())));
    }
}
