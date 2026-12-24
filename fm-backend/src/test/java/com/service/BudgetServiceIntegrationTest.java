package com.service;

import com.dto.Segment;
import com.dto.SegmentBudget;
import com.dto.request.SetBudgetRequest;
import com.dto.response.BudgetResponse;
import com.repository.SegmentBudgetRepository;
import com.repository.SegmentRepository;
import org.springframework.dao.DataIntegrityViolationException;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import(BudgetService.class)
class BudgetServiceIntegrationTest {

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private SegmentBudgetRepository budgetRepository;

    private Segment car;
    private Segment food;

    @BeforeEach
    void setUp() {
        car = segmentRepository.save(new Segment("Car"));
        food = segmentRepository.save(new Segment("Supermarket"));
    }

    private SetBudgetRequest budget(String amount, int year, int month) {
        return new SetBudgetRequest(new BigDecimal(amount), YearMonth.of(year, month));
    }

    @Test
    void setsABudgetFromAMonth() throws FileNotFoundException {
        BudgetResponse response = budgetService.setBudget(car.getId(), budget("100.00", 2026, 4));

        assertEquals(new BudgetResponse(car.getId(), "Car", new BigDecimal("100.00"), YearMonth.of(2026, 4)), response);
    }

    @Test
    void settingTheSameMonthAgainReplacesTheAmount() throws FileNotFoundException {
        budgetService.setBudget(car.getId(), budget("100", 2026, 4));
        budgetService.setBudget(car.getId(), budget("120", 2026, 4));

        List<BudgetResponse> budgets = budgetService.getBudgets();
        assertEquals(1, budgets.size());
        assertEquals(0, new BigDecimal("120").compareTo(budgets.get(0).monthlyAmount()));
    }

    @Test
    void aLaterMonthKeepsTheEarlierAmountAsHistory() throws FileNotFoundException {
        budgetService.setBudget(car.getId(), budget("120", 2026, 9));
        budgetService.setBudget(car.getId(), budget("100", 2026, 4));
        budgetService.setBudget(food.getId(), budget("300", 2026, 4));

        List<BudgetResponse> budgets = budgetService.getBudgets();
        assertEquals(3, budgets.size());
        assertEquals(YearMonth.of(2026, 4), budgets.get(0).startMonth());
        assertEquals(YearMonth.of(2026, 9), budgets.get(1).startMonth());
        assertEquals("Supermarket", budgets.get(2).segmentName());
    }

    @Test
    void aZeroBudgetIsAllowedToStopBudgeting() throws FileNotFoundException {
        BudgetResponse response = budgetService.setBudget(car.getId(), budget("0", 2026, 4));

        assertEquals(0, BigDecimal.ZERO.compareTo(response.monthlyAmount()));
    }

    @Test
    void aNegativeBudgetIsRejected() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> budgetService.setBudget(car.getId(), budget("-1", 2026, 4)));

        assertEquals("Monthly amount cannot be negative", exception.getMessage());
    }

    @Test
    void missingAmountOrMonthIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> budgetService.setBudget(car.getId(), new SetBudgetRequest(null, YearMonth.of(2026, 4))));
        assertThrows(IllegalArgumentException.class,
                () -> budgetService.setBudget(car.getId(), new SetBudgetRequest(BigDecimal.TEN, null)));
    }

    @Test
    void amountsAreKeptToPence() throws FileNotFoundException {
        BudgetResponse response = budgetService.setBudget(car.getId(), budget("12.345", 2026, 4));

        assertEquals(new BigDecimal("12.35"), response.monthlyAmount());
    }

    @Test
    void anUnreasonablyLargeAmountIsRejected() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> budgetService.setBudget(car.getId(), budget("1000000000.01", 2026, 4)));

        assertEquals("Monthly amount is too large", exception.getMessage());
    }

    @Test
    void theDatabaseRejectsTwoBudgetsForTheSameSegmentAndMonth() {
        budgetRepository.saveAndFlush(new SegmentBudget(car, BigDecimal.TEN, LocalDate.of(2026, 4, 1)));

        assertThrows(DataIntegrityViolationException.class,
                () -> budgetRepository.saveAndFlush(new SegmentBudget(car, BigDecimal.ONE, LocalDate.of(2026, 4, 1))));
    }

    @Test
    void anUnknownSegmentThrowsNotFound() {
        assertThrows(FileNotFoundException.class, () -> budgetService.setBudget(999999, budget("10", 2026, 4)));
    }

    @Test
    void deletingRemovesEveryBudgetForTheSegmentOnly() throws FileNotFoundException {
        budgetService.setBudget(car.getId(), budget("100", 2026, 4));
        budgetService.setBudget(car.getId(), budget("120", 2026, 9));
        budgetService.setBudget(food.getId(), budget("300", 2026, 4));

        budgetService.deleteBudgets(car.getId());

        List<BudgetResponse> budgets = budgetService.getBudgets();
        assertEquals(1, budgets.size());
        assertEquals("Supermarket", budgets.get(0).segmentName());
        assertTrue(budgets.stream().noneMatch(b -> b.segmentId() == car.getId()));
    }
}
