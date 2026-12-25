package com.service;

import com.dto.BankAccount;
import com.dto.BudgetPeriod;
import com.dto.PayeeSegmentRule;
import com.dto.Segment;
import com.dto.SegmentBudget;
import com.dto.SegmentGroup;
import com.dto.SegmentRole;
import com.dto.Transaction;
import com.dto.request.SetBudgetRequest;
import com.dto.response.SegmentTransactionCountResponse;
import com.dto.response.MergeSegmentResponse;
import com.repository.AccountRepository;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.SegmentBudgetRepository;
import com.repository.SegmentGroupRepository;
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
import java.util.stream.Collectors;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({SegmentService.class, BudgetService.class})
class SegmentManagementIntegrationTest {

    @Autowired
    private SegmentService segmentService;

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private SegmentGroupRepository segmentGroupRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private SegmentBudgetRepository segmentBudgetRepository;

    private BankAccount account;
    private Segment car;
    private Segment transport;

    @BeforeEach
    void setUp() {
        account = accountRepository.save(new BankAccount("Current", "11", "111", BigDecimal.ZERO, LocalDate.of(2026, 1, 1)));
        car = segmentRepository.save(new Segment("Car"));
        transport = segmentRepository.save(new Segment("Transport"));
    }

    private Transaction transactionIn(String segment) {
        Transaction transaction = new Transaction(LocalDate.of(2026, 3, 1), account, new BigDecimal("-10"), null, "PAYEE", "");
        transaction.setSegment(segment);
        return transactionRepository.save(transaction);
    }

    private void budget(Segment segment, String amount, int month) throws FileNotFoundException {
        budgetService.setBudget(segment.getId(), new SetBudgetRequest(new BigDecimal(amount), YearMonth.of(2026, month)));
    }

    private List<String> budgetsFor(Segment segment) {
        return budgetService.getBudgets().stream()
                .filter(budget -> budget.segmentId() == segment.getId())
                .map(budget -> budget.startMonth() + "=" + budget.monthlyAmount().stripTrailingZeros().toPlainString())
                .toList();
    }

    // ---- merge ----

    @Test
    void mergingMovesTransactionsAndRulesAndDeletesTheSource() throws FileNotFoundException {
        Transaction first = transactionIn("Car");
        Transaction second = transactionIn("Car");
        Transaction other = transactionIn("Transport");
        payeeSegmentRuleRepository.save(new PayeeSegmentRule("SHELL", "Car"));

        MergeSegmentResponse response = segmentService.mergeSegment(car.getId(), transport.getId());

        assertEquals(2, response.movedTransactionCount());
        assertEquals(1, response.movedRuleCount());
        assertEquals("Transport", response.segment().getName());
        for (Transaction transaction : List.of(first, second, other)) {
            assertEquals("Transport", transactionRepository.findById(transaction.getId()).orElseThrow().getSegment());
        }
        assertEquals("Transport", payeeSegmentRuleRepository.findByPaidTo("SHELL").orElseThrow().getSegment());
        assertTrue(segmentRepository.findById(car.getId()).isEmpty());
    }

    @Test
    void mergingAddsTheBudgetsTogetherMonthByMonth() throws FileNotFoundException {
        budget(car, "50", 1);
        budget(car, "80", 4);
        budget(transport, "100", 3);

        segmentService.mergeSegment(car.getId(), transport.getId());

        assertEquals(List.of("2026-01=50", "2026-03=150", "2026-04=180"), budgetsFor(transport));
        assertTrue(budgetService.getBudgets().stream().noneMatch(budget -> budget.segmentName().equals("Car")));
    }

    @Test
    void aTargetBudgetThatMergingDoesntChangeKeepsHowItWasEntered() throws FileNotFoundException {
        SegmentBudget yearly = segmentBudgetRepository.save(new SegmentBudget(transport, new BigDecimal("100.00"), LocalDate.of(2026, 1, 1)));
        yearly.setAmount(new BigDecimal("100.00"), new BigDecimal("1200.00"), BudgetPeriod.YEAR);
        segmentBudgetRepository.save(yearly);
        budget(car, "30", 4);

        segmentService.mergeSegment(car.getId(), transport.getId());

        List<SegmentBudget> rows = segmentBudgetRepository.findAllBySegment_IdOrderByStartMonthAsc(transport.getId());
        assertEquals(BudgetPeriod.YEAR, rows.get(0).getPeriod());
        assertEquals(0, new BigDecimal("1200").compareTo(rows.get(0).getEnteredAmount()));
        assertEquals(0, new BigDecimal("130").compareTo(rows.get(1).getMonthlyAmount()));
        assertEquals(BudgetPeriod.MONTH, rows.get(1).getPeriod());
    }

    @Test
    void mergingIntoASegmentWithNoBudgetKeepsTheSourcesBudget() throws FileNotFoundException {
        budget(car, "50", 1);

        segmentService.mergeSegment(car.getId(), transport.getId());

        assertEquals(List.of("2026-01=50"), budgetsFor(transport));
    }

    // A single budget history can't hold both segments' stops, so a source that stopped budgeting
    // carries on at the target's amount. Documented in docs/finance-rules.md.
    @Test
    void aSourceThatStoppedBudgetingLeavesTheTargetsAmountFromThatMonth() throws FileNotFoundException {
        budget(car, "100", 1);
        budget(car, "0", 3);
        budget(transport, "50", 1);

        segmentService.mergeSegment(car.getId(), transport.getId());

        assertEquals(List.of("2026-01=150", "2026-03=50"), budgetsFor(transport));
    }

    @Test
    void budgetsStartingInTheSameMonthAreAddedIntoOneRow() throws FileNotFoundException {
        budget(car, "40", 2);
        budget(transport, "60", 2);

        segmentService.mergeSegment(car.getId(), transport.getId());

        assertEquals(List.of("2026-02=100"), budgetsFor(transport));
    }

    @Test
    void mergingMovesTransactionsWhoseSegmentNameDiffersOnlyByCase() throws FileNotFoundException {
        Transaction lowerCase = transactionIn("car");

        assertEquals(1, segmentService.previewMerge(car.getId()).transactionCount());
        segmentService.mergeSegment(car.getId(), transport.getId());

        assertEquals("Transport", transactionRepository.findById(lowerCase.getId()).orElseThrow().getSegment());
    }

    @Test
    void anArchivedSegmentCantBeMergedInto() throws FileNotFoundException {
        segmentService.setArchived(transport.getId(), true);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> segmentService.mergeSegment(car.getId(), transport.getId()));

        assertEquals("Unarchive 'Transport' before merging into it", exception.getMessage());
        assertTrue(segmentRepository.findById(car.getId()).isPresent());
    }

    @Test
    void theTargetKeepsItsOwnRoleAndGroup() throws FileNotFoundException {
        SegmentGroup essentials = segmentGroupRepository.save(new SegmentGroup("Essentials", 0));
        segmentService.setSegmentGroup(transport.getId(), essentials.getId());
        segmentService.setSegmentRole(car.getId(), SegmentRole.SAVINGS);

        Segment merged = segmentService.mergeSegment(car.getId(), transport.getId()).segment();

        assertEquals(SegmentRole.SPENDING, merged.getRole());
        assertEquals("Essentials", merged.getGroup().getName());
    }

    @Test
    void aSegmentCantBeMergedIntoItselfOrNothing() {
        assertThrows(IllegalArgumentException.class, () -> segmentService.mergeSegment(car.getId(), car.getId()));
        assertThrows(IllegalArgumentException.class, () -> segmentService.mergeSegment(car.getId(), null));
    }

    @Test
    void mergingWithAnUnknownSegmentThrowsNotFoundAndChangesNothing() {
        Transaction transaction = transactionIn("Car");

        assertThrows(FileNotFoundException.class, () -> segmentService.mergeSegment(car.getId(), 999999));
        assertThrows(FileNotFoundException.class, () -> segmentService.mergeSegment(999999, transport.getId()));
        assertEquals("Car", transactionRepository.findById(transaction.getId()).orElseThrow().getSegment());
    }

    @Test
    void thePreviewShowsWhatAMergeWouldMove() throws FileNotFoundException {
        transactionIn("Car");
        transactionIn("Car");
        payeeSegmentRuleRepository.save(new PayeeSegmentRule("SHELL", "Car"));
        budgetService.setBudget(car.getId(), new SetBudgetRequest(new BigDecimal("75"), YearMonth.now().minusMonths(2)));
        budgetService.setBudget(car.getId(), new SetBudgetRequest(new BigDecimal("90"), YearMonth.now().plusMonths(1)));

        var preview = segmentService.previewMerge(car.getId());

        assertEquals(2, preview.transactionCount());
        assertEquals(1, preview.ruleCount());
        assertEquals(0, new BigDecimal("75").compareTo(preview.monthlyBudget()));
    }

    @Test
    void thePreviewShowsNoBudgetWhenThereIsNoneThisMonth() throws FileNotFoundException {
        budgetService.setBudget(car.getId(), new SetBudgetRequest(new BigDecimal("90"), YearMonth.now().plusMonths(1)));
        budgetService.setBudget(transport.getId(), new SetBudgetRequest(BigDecimal.ZERO, YearMonth.now()));

        assertEquals(null, segmentService.previewMerge(car.getId()).monthlyBudget());
        assertEquals(null, segmentService.previewMerge(transport.getId()).monthlyBudget());
        assertThrows(FileNotFoundException.class, () -> segmentService.previewMerge(999999));
    }

    // ---- adding ----

    @Test
    void addingASegmentTrimsTheNameAndMakesItSpending() {
        Segment added = segmentService.addSegment("  Pets ");

        assertEquals("Pets", added.getName());
        assertEquals(SegmentRole.SPENDING, added.getRole());
    }

    @Test
    void blankAndDuplicateNamesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> segmentService.addSegment("  "));
        IllegalArgumentException duplicate = assertThrows(IllegalArgumentException.class, () -> segmentService.addSegment("car"));

        assertEquals("A segment named 'car' already exists", duplicate.getMessage());
        assertEquals(2, segmentRepository.count());
    }

    // ---- archive and delete ----

    @Test
    void archivingKeepsTheSegmentAndItsTransactions() throws FileNotFoundException {
        Transaction transaction = transactionIn("Car");

        assertTrue(segmentService.setArchived(car.getId(), true).isArchived());
        assertEquals("Car", transactionRepository.findById(transaction.getId()).orElseThrow().getSegment());
        assertFalse(segmentService.setArchived(car.getId(), false).isArchived());
    }

    @Test
    void aSegmentInUseCantBeDeleted() {
        transactionIn("Car");

        assertThrows(IllegalArgumentException.class, () -> segmentService.deleteSegment(car.getId()));
        assertTrue(segmentRepository.findById(car.getId()).isPresent());
    }

    @Test
    void anUnusedSegmentIsDeletedWithItsBudget() throws FileNotFoundException {
        budget(car, "50", 1);

        segmentService.deleteSegment(car.getId());

        assertTrue(segmentRepository.findById(car.getId()).isEmpty());
        assertTrue(budgetsFor(car).isEmpty());
    }

    // ---- groups ----

    @Test
    void newGroupsGoAtTheEnd() {
        segmentService.createGroup("Income");
        SegmentGroup pets = segmentService.createGroup("  Pets  ");

        assertEquals("Pets", pets.getName());
        assertEquals(List.of("Income", "Pets"), segmentService.getGroups().stream().map(SegmentGroup::getName).toList());
    }

    @Test
    void groupNamesMustBeGivenAndUnique() throws FileNotFoundException {
        SegmentGroup income = segmentService.createGroup("Income");
        SegmentGroup pets = segmentService.createGroup("Pets");

        assertThrows(IllegalArgumentException.class, () -> segmentService.createGroup(" "));
        assertThrows(IllegalArgumentException.class, () -> segmentService.createGroup("income"));
        assertThrows(IllegalArgumentException.class, () -> segmentService.renameGroup(pets.getId(), "INCOME"));
        assertEquals("Animals", segmentService.renameGroup(pets.getId(), "Animals").getName());
        assertEquals("income", segmentService.renameGroup(income.getId(), "income").getName());
    }

    @Test
    void groupsCanBeMovedUpAndDown() throws FileNotFoundException {
        SegmentGroup income = segmentService.createGroup("Income");
        segmentService.createGroup("Giving");
        SegmentGroup savings = segmentService.createGroup("Savings");

        segmentService.moveGroup(savings.getId(), "up");
        assertEquals(List.of("Income", "Savings", "Giving"), groupNames());

        segmentService.moveGroup(income.getId(), "down");
        assertEquals(List.of("Savings", "Income", "Giving"), groupNames());

        segmentService.moveGroup(savings.getId(), "up");
        assertEquals(List.of("Savings", "Income", "Giving"), groupNames());
        assertThrows(IllegalArgumentException.class, () -> segmentService.moveGroup(savings.getId(), "sideways"));
    }

    @Test
    void onlyEmptyGroupsCanBeDeleted() throws FileNotFoundException {
        SegmentGroup essentials = segmentService.createGroup("Essentials");
        SegmentGroup pets = segmentService.createGroup("Pets");
        segmentService.setSegmentGroup(transport.getId(), essentials.getId());

        assertThrows(IllegalArgumentException.class, () -> segmentService.deleteGroup(essentials.getId()));
        segmentService.deleteGroup(pets.getId());

        assertEquals(List.of("Essentials"), groupNames());
        assertThrows(FileNotFoundException.class, () -> segmentService.deleteGroup(pets.getId()));
    }

    @Test
    void eachSegmentHasItsTransactionCountIgnoringCaseAndUnusedOnesHaveZero() {
        transactionIn("Car");
        transactionIn("car");
        transactionIn("Transport");
        transactionIn("Undefined");

        Map<Integer, Long> counts = segmentService.getTransactionCounts().stream()
                .collect(Collectors.toMap(SegmentTransactionCountResponse::segmentId, SegmentTransactionCountResponse::transactionCount));

        assertEquals(2L, counts.get(car.getId()));
        assertEquals(1L, counts.get(transport.getId()));
        assertEquals(segmentRepository.count(), counts.size());
    }

    @Test
    void anUnusedSegmentCanBeRenamed() throws FileNotFoundException {
        Segment unused = segmentRepository.save(new Segment("Gifts"));

        segmentService.renameSegment(unused.getId(), "Presents");

        assertEquals("Presents", segmentRepository.findById(unused.getId()).orElseThrow().getName());
    }

    @Test
    void mergingASegmentThatCountsTowardsTheIsaAllowanceKeepsItCounting() throws FileNotFoundException {
        Segment isa = new Segment("ISA");
        isa.setCountsTowardsIsa(true);
        isa = segmentRepository.save(isa);

        segmentService.mergeSegment(isa.getId(), transport.getId());

        assertTrue(segmentRepository.findById(transport.getId()).orElseThrow().isCountsTowardsIsa());
    }

    private List<String> groupNames() {
        return segmentService.getGroups().stream().map(SegmentGroup::getName).toList();
    }

    @Test
    void theStartingListIsSeventeenSegmentsInSixGroups() {
        segmentRepository.deleteAll();

        segmentService.ensureStartingSegments();

        assertEquals(List.of("Income", "Giving", "Essentials", "Lifestyle", "Other", "Savings"), groupNames());
        assertEquals(17, segmentRepository.count());
        assertEquals(SegmentRole.TAKE_HOME_PAY, segmentRepository.findByNameIgnoreCase("Salary").orElseThrow().getRole());
        assertEquals("Essentials", segmentRepository.findByNameIgnoreCase("Transport").orElseThrow().getGroup().getName());
    }
}
