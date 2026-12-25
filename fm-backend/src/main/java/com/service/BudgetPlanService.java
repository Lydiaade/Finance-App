package com.service;

import com.dto.BudgetPeriod;
import com.dto.Segment;
import com.dto.SegmentBudget;
import com.dto.SegmentRole;
import com.dto.request.SaveBudgetsRequest;
import com.dto.response.BudgetPlanResponse;
import com.dto.response.MonthlyDashboardResponse;
import com.dto.response.SegmentBudgetLineResponse;
import com.repository.SegmentBudgetRepository;
import com.repository.SegmentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

// The Set budgets screen: budgets for every spending segment from a chosen month, with the last
// three full months' averages to set them against. Each plan works out three full months of the
// dashboard, which is fine at personal scale; a lighter calculation would help with years of history.
@Service
public class BudgetPlanService {

    private static final int AVERAGE_MONTHS = 3;
    private static final BigDecimal MAXIMUM_MONTHLY_AMOUNT = new BigDecimal("1000000000");
    private static final String SAVINGS_TARGET_NAME = "Savings";

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private SegmentBudgetRepository segmentBudgetRepository;

    @Autowired
    private SettingsService settingsService;

    @Transactional(readOnly = true)
    public BudgetPlanResponse getPlan(YearMonth startMonth) {
        Map<Integer, BigDecimal> actualTotals = new HashMap<>();
        BigDecimal availableTotal = BigDecimal.ZERO;
        BigDecimal savedTotal = BigDecimal.ZERO;
        YearMonth thisMonth = YearMonth.now();
        for (int i = 1; i <= AVERAGE_MONTHS; i++) {
            MonthlyDashboardResponse month = dashboardService.getMonth(thisMonth.minusMonths(i));
            availableTotal = availableTotal.add(month.summary().availableIncome());
            savedTotal = savedTotal.add(month.summary().saved());
            month.groups().stream()
                    .flatMap(group -> group.segments().stream())
                    .filter(line -> line.segmentId() != null)
                    .forEach(line -> actualTotals.merge(line.segmentId(), line.actual(), BigDecimal::add));
        }

        Map<Integer, List<SegmentBudget>> budgetsBySegment = new HashMap<>();
        for (SegmentBudget budget : segmentBudgetRepository.findAllByOrderBySegment_IdAscStartMonthAsc()) {
            budgetsBySegment.computeIfAbsent(budget.getSegment().getId(), id -> new ArrayList<>()).add(budget);
        }

        List<Segment> active = segmentRepository.findAll().stream().filter(segment -> !segment.isArchived()).toList();
        List<BudgetPlanResponse.Line> lines = active.stream()
                .filter(segment -> StartingSegments.effectiveRole(segment) == SegmentRole.SPENDING)
                .sorted(Comparator.comparingInt((Segment segment) -> segment.getGroup() == null ? Integer.MAX_VALUE : segment.getGroup().getPosition())
                        .thenComparing(Segment::getName, String.CASE_INSENSITIVE_ORDER))
                .map(segment -> line(segment, actualTotals, budgetsBySegment, startMonth))
                .toList();
        // The savings target is set against everything saved, including moves between accounts.
        Map<Integer, BigDecimal> savedByTarget = new HashMap<>();
        BigDecimal saved = savedTotal;
        BudgetPlanResponse.Line savingsTarget = savingsTargetSegment(active)
                .map(segment -> {
                    savedByTarget.put(segment.getId(), saved);
                    return line(segment, savedByTarget, budgetsBySegment, startMonth);
                })
                .orElse(null);

        return new BudgetPlanResponse(startMonth, average(availableTotal),
                settingsService.getSettings().isCarryOverBudgets(), savingsTarget, lines);
    }

    // Every budget is checked before anything is saved, and they're saved in one transaction, so
    // they succeed or fail together. Budgets before startMonth are never touched.
    @Transactional
    public void save(SaveBudgetsRequest request) {
        if (request.startMonth() == null) {
            throw new IllegalArgumentException("Choose the month the budgets start from");
        }
        List<SaveBudgetsRequest.Entry> entries = request.budgets() == null ? List.of() : request.budgets();
        Map<Integer, Segment> segments = new HashMap<>();
        for (SaveBudgetsRequest.Entry entry : entries) {
            if (entry.segmentId() == null) {
                throw new IllegalArgumentException("Each budget needs a segment");
            }
            if (segments.containsKey(entry.segmentId())) {
                throw new IllegalArgumentException("A segment can only have one budget per save");
            }
            Segment segment = segmentRepository.findById(entry.segmentId())
                    .orElseThrow(() -> new IllegalArgumentException("Segment " + entry.segmentId() + " doesn't exist"));
            if (entry.amount() == null || entry.amount().signum() < 0) {
                throw new IllegalArgumentException("The budget for " + segment.getName() + " must be £0 or more");
            }
            if (monthlyAmount(entry).compareTo(MAXIMUM_MONTHLY_AMOUNT) > 0) {
                throw new IllegalArgumentException("The budget for " + segment.getName() + " is too large");
            }
            segments.put(entry.segmentId(), segment);
        }

        LocalDate startMonth = request.startMonth().atDay(1);
        for (SaveBudgetsRequest.Entry entry : entries) {
            Segment segment = segments.get(entry.segmentId());
            BigDecimal monthly = monthlyAmount(entry);
            SegmentBudget budget = segmentBudgetRepository.findBySegment_IdAndStartMonth(segment.getId(), startMonth)
                    .orElseGet(() -> new SegmentBudget(segment, monthly, startMonth));
            budget.setAmount(monthly, entry.amount().setScale(2, RoundingMode.HALF_UP), periodOf(entry));
            segmentBudgetRepository.save(budget);
        }
        if (request.carryOverBudgets() != null) {
            settingsService.setCarryOverBudgets(request.carryOverBudgets());
        }
    }

    private BudgetPlanResponse.Line line(Segment segment, Map<Integer, BigDecimal> actualTotals,
                                         Map<Integer, List<SegmentBudget>> budgetsBySegment, YearMonth startMonth) {
        SegmentBudget inForce = null;
        for (SegmentBudget budget : budgetsBySegment.getOrDefault(segment.getId(), List.of())) {
            if (!YearMonth.from(budget.getStartMonth()).isAfter(startMonth)) {
                inForce = budget;
            }
        }
        boolean hasBudget = inForce != null && inForce.getMonthlyAmount().signum() > 0;
        return new BudgetPlanResponse.Line(
                segment.getId(),
                segment.getName(),
                segment.getGroup() == null ? null : segment.getGroup().getName(),
                average(actualTotals.getOrDefault(segment.getId(), BigDecimal.ZERO)),
                hasBudget ? inForce.getMonthlyAmount() : null,
                hasBudget ? inForce.getEnteredAmount() : null,
                hasBudget ? inForce.getPeriod() : null);
    }

    // The savings target is the budget of the segment called Savings with the Savings role, or the
    // first Savings-role segment if none is called that.
    private Optional<Segment> savingsTargetSegment(List<Segment> active) {
        List<Segment> savings = active.stream()
                .filter(segment -> StartingSegments.effectiveRole(segment) == SegmentRole.SAVINGS)
                .sorted(Comparator.comparingInt(Segment::getId))
                .toList();
        return savings.stream()
                .filter(segment -> SAVINGS_TARGET_NAME.equalsIgnoreCase(segment.getName()))
                .findFirst()
                .or(() -> savings.stream().findFirst());
    }

    private BigDecimal monthlyAmount(SaveBudgetsRequest.Entry entry) {
        BigDecimal amount = entry.amount();
        return periodOf(entry) == BudgetPeriod.YEAR
                ? amount.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP)
                : amount.setScale(2, RoundingMode.HALF_UP);
    }

    private BudgetPeriod periodOf(SaveBudgetsRequest.Entry entry) {
        return entry.period() == null ? BudgetPeriod.MONTH : entry.period();
    }

    private BigDecimal average(BigDecimal total) {
        return total.divide(BigDecimal.valueOf(AVERAGE_MONTHS), 2, RoundingMode.HALF_UP);
    }
}
