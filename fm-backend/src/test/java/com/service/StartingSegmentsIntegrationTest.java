package com.service;

import com.dto.Segment;
import com.dto.SegmentGroup;
import com.dto.SegmentRole;
import com.dto.request.SetBudgetRequest;
import com.repository.SegmentGroupRepository;
import com.repository.SegmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({SegmentService.class, BudgetService.class})
class StartingSegmentsIntegrationTest {

    @Autowired
    private SegmentService segmentService;

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private SegmentGroupRepository segmentGroupRepository;

    private int startingSegmentCount() {
        return StartingSegments.GROUPS.values().stream().mapToInt(List::size).sum();
    }

    private Segment segmentNamed(String name) {
        return segmentRepository.findByNameIgnoreCase(name).orElseThrow();
    }

    @Test
    void createsEveryStartingGroupInOrderWithItsSegments() {
        segmentService.ensureStartingSegments();

        List<SegmentGroup> groups = segmentService.getGroups();
        assertEquals(List.copyOf(StartingSegments.GROUPS.keySet()), groups.stream().map(SegmentGroup::getName).toList());
        assertEquals(startingSegmentCount(), segmentRepository.count());
        assertEquals("Essentials", segmentNamed("Supermarket").getGroup().getName());
        assertEquals("Savings", segmentNamed("Investments").getGroup().getName());
        assertEquals("Other", segmentNamed("Credit card payment").getGroup().getName());
    }

    @Test
    void startingSegmentsGetTheirRoles() {
        segmentService.ensureStartingSegments();

        assertEquals(SegmentRole.TAKE_HOME_PAY, segmentNamed("Salary").getRole());
        assertEquals(SegmentRole.OTHER_INCOME, segmentNamed("Other income").getRole());
        assertEquals(SegmentRole.GIVING, segmentNamed("Tithe").getRole());
        assertEquals(SegmentRole.SPENDING, segmentNamed("Supermarket").getRole());
        assertEquals(SegmentRole.REPAYMENT, segmentNamed("Repayments from others").getRole());
        assertEquals(SegmentRole.TRANSFER_ONLY, segmentNamed("Credit card payment").getRole());
        assertEquals(SegmentRole.SAVINGS, segmentNamed("Investments").getRole());
    }

    @Test
    void anExistingSegmentReusedAsAStartingOneTakesItsRole() {
        segmentRepository.save(new Segment("Repayments from others"));

        segmentService.ensureStartingSegments();

        assertEquals(SegmentRole.REPAYMENT, segmentNamed("Repayments from others").getRole());
    }

    @Test
    void segmentsSavedBeforeRolesExistedAreGivenOneFromTheirNameOrGroup() {
        segmentService.ensureStartingSegments();
        SegmentGroup savings = segmentGroupRepository.findByNameIgnoreCase("Savings").orElseThrow();
        Segment pot = legacySegment("Holiday pot", savings);
        Segment salary = legacySegment("salary", null);
        Segment dog = legacySegment("Dog", null);

        segmentService.assignMissingRoles();

        assertEquals(SegmentRole.SAVINGS, segmentRepository.findById(pot.getId()).orElseThrow().getRole());
        assertEquals(SegmentRole.TAKE_HOME_PAY, segmentRepository.findById(salary.getId()).orElseThrow().getRole());
        assertEquals(SegmentRole.SPENDING, segmentRepository.findById(dog.getId()).orElseThrow().getRole());
        assertTrue(segmentRepository.findAllByRoleIsNull().isEmpty());
    }

    @Test
    void assigningMissingRolesNeverChangesAChosenRole() throws FileNotFoundException {
        segmentService.ensureStartingSegments();
        segmentService.setSegmentRole(segmentNamed("Salary").getId(), SegmentRole.OTHER_INCOME);

        segmentService.assignMissingRoles();

        assertEquals(SegmentRole.OTHER_INCOME, segmentNamed("Salary").getRole());
    }

    @Test
    void aNewSegmentIsSpendingUntilChanged() {
        assertEquals(SegmentRole.SPENDING, segmentService.getOrCreateSegment("Dog").getRole());
    }

    @Test
    void settingARoleRequiresARoleAndAKnownSegment() {
        Segment dog = segmentService.getOrCreateSegment("Dog");

        assertThrows(IllegalArgumentException.class, () -> segmentService.setSegmentRole(dog.getId(), null));
        assertThrows(FileNotFoundException.class, () -> segmentService.setSegmentRole(999999, SegmentRole.SAVINGS));
    }

    @Test
    void movingASpendingSegmentIntoAGroupGivesItThatGroupsRole() throws FileNotFoundException {
        segmentService.ensureStartingSegments();
        Segment fund = segmentService.getOrCreateSegment("Church building fund");
        Segment pot = segmentService.getOrCreateSegment("House deposit");
        Segment dividends = segmentService.getOrCreateSegment("Dividends");

        assertEquals(SegmentRole.GIVING, segmentService.setSegmentGroup(fund.getId(), groupId("Giving")).getRole());
        assertEquals(SegmentRole.SAVINGS, segmentService.setSegmentGroup(pot.getId(), groupId("Savings")).getRole());
        assertEquals(SegmentRole.OTHER_INCOME, segmentService.setSegmentGroup(dividends.getId(), groupId("Income")).getRole());
    }

    @Test
    void movingASegmentKeepsARoleTheUserChose() throws FileNotFoundException {
        segmentService.ensureStartingSegments();
        Segment pot = segmentService.getOrCreateSegment("House deposit");
        segmentService.setSegmentRole(pot.getId(), SegmentRole.TRANSFER_ONLY);

        assertEquals(SegmentRole.TRANSFER_ONLY, segmentService.setSegmentGroup(pot.getId(), groupId("Savings")).getRole());
        assertEquals(SegmentRole.GIVING, segmentService.setSegmentGroup(segmentNamed("Tithe").getId(), groupId("Essentials")).getRole());
    }

    @Test
    void twoStartupsInARowChangeNothing() {
        segmentService.ensureStartingSegments();
        segmentService.assignMissingRoles();
        List<String> first = segmentRepository.findAll().stream().map(s -> s.getName() + ":" + s.getRole() + ":" + s.getGroup().getName()).sorted().toList();

        segmentService.ensureStartingSegments();
        segmentService.assignMissingRoles();

        assertEquals(first, segmentRepository.findAll().stream().map(s -> s.getName() + ":" + s.getRole() + ":" + s.getGroup().getName()).sorted().toList());
    }

    private int groupId(String name) {
        return segmentGroupRepository.findByNameIgnoreCase(name).orElseThrow().getId();
    }

    private Segment legacySegment(String name, SegmentGroup group) {
        Segment segment = new Segment(name);
        segment.setRole(null);
        segment.setGroup(group);
        return segmentRepository.save(segment);
    }

    @Test
    void runningAgainCreatesNothingNew() {
        segmentService.ensureStartingSegments();
        segmentService.ensureStartingSegments();

        assertEquals(StartingSegments.GROUPS.size(), segmentGroupRepository.count());
        assertEquals(startingSegmentCount(), segmentRepository.count());
    }

    @Test
    void reusesAnExistingSegmentWithTheSameNameIgnoringCase() {
        segmentRepository.save(new Segment("supermarket"));

        segmentService.ensureStartingSegments();

        assertEquals(startingSegmentCount(), segmentRepository.count());
        Segment existing = segmentNamed("supermarket");
        assertEquals("supermarket", existing.getName());
        assertEquals("Essentials", existing.getGroup().getName());
    }

    @Test
    void leavesASegmentTheUserMovedInItsNewGroup() throws FileNotFoundException {
        segmentService.ensureStartingSegments();
        SegmentGroup leisure = segmentGroupRepository.findByNameIgnoreCase("Lifestyle").orElseThrow();
        segmentService.setSegmentGroup(segmentNamed("Transport").getId(), leisure.getId());

        segmentService.ensureStartingSegments();

        assertEquals("Lifestyle", segmentNamed("Transport").getGroup().getName());
    }

    @Test
    void doesNotBringBackAStartingSegmentTheUserDeletedOrRenamed() throws FileNotFoundException {
        segmentService.ensureStartingSegments();
        segmentService.deleteSegment(segmentNamed("Holidays").getId());
        segmentService.renameSegment(segmentNamed("Bills").getId(), "Monthly bills");

        segmentService.ensureStartingSegments();

        assertTrue(segmentRepository.findByNameIgnoreCase("Holidays").isEmpty());
        assertTrue(segmentRepository.findByNameIgnoreCase("Bills").isEmpty());
        assertEquals("Essentials", segmentNamed("Monthly bills").getGroup().getName());
    }

    @Test
    void copesWithTwoExistingSegmentsWhoseNamesDifferOnlyByCase() {
        Segment first = segmentRepository.save(new Segment("Supermarket"));
        Segment second = segmentRepository.save(new Segment("SUPERMARKET"));

        segmentService.ensureStartingSegments();

        assertEquals("Essentials", segmentRepository.findById(first.getId()).orElseThrow().getGroup().getName());
        assertNull(segmentRepository.findById(second.getId()).orElseThrow().getGroup());
    }

    @Test
    void leavesTheUsersOwnSegmentsUngrouped() {
        segmentRepository.save(new Segment("Dog"));

        segmentService.ensureStartingSegments();

        assertNull(segmentNamed("Dog").getGroup());
    }

    @Test
    void aSegmentCanBeTakenOutOfItsGroup() throws FileNotFoundException {
        segmentService.ensureStartingSegments();

        Segment updated = segmentService.setSegmentGroup(segmentNamed("Transport").getId(), null);

        assertNull(updated.getGroup());
    }

    @Test
    void movingToAnUnknownGroupIsRejected() {
        segmentService.ensureStartingSegments();
        int carId = segmentNamed("Transport").getId();

        assertThrows(IllegalArgumentException.class, () -> segmentService.setSegmentGroup(carId, 999999));
    }

    @Test
    void movingAnUnknownSegmentThrowsNotFound() {
        assertThrows(FileNotFoundException.class, () -> segmentService.setSegmentGroup(999999, null));
    }

    @Test
    void deletingASegmentWithABudgetRemovesBoth() throws FileNotFoundException {
        Segment car = segmentRepository.save(new Segment("Car"));
        budgetService.setBudget(car.getId(), new SetBudgetRequest(new BigDecimal("100"), YearMonth.of(2026, 1)));

        segmentService.deleteSegment(car.getId());

        assertTrue(segmentRepository.findById(car.getId()).isEmpty());
        assertTrue(budgetService.getBudgets().isEmpty());
    }
}
