package com.service;

import com.dto.Segment;
import com.dto.SegmentBudget;
import com.dto.request.SetBudgetRequest;
import com.dto.response.BudgetResponse;
import com.repository.SegmentBudgetRepository;
import com.repository.SegmentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

@Service
public class BudgetService {

    private static final BigDecimal MAXIMUM_MONTHLY_AMOUNT = new BigDecimal("1000000000");

    @Autowired
    private SegmentBudgetRepository segmentBudgetRepository;

    @Autowired
    private SegmentRepository segmentRepository;

    // Every budget change, oldest first for each segment.
    public List<BudgetResponse> getBudgets() {
        List<BudgetResponse> budgets = new ArrayList<>();
        for (SegmentBudget budget : segmentBudgetRepository.findAllByOrderBySegment_IdAscStartMonthAsc()) {
            budgets.add(BudgetResponse.from(budget));
        }
        return budgets;
    }

    // Setting a budget for a month that already has one replaces it; otherwise it starts a new
    // amount from that month. A zero amount stops budgeting from that month.
    @Transactional
    public BudgetResponse setBudget(int segmentId, SetBudgetRequest request) throws FileNotFoundException {
        if (request.monthlyAmount() == null || request.startMonth() == null) {
            throw new IllegalArgumentException("Monthly amount and start month are required");
        }
        if (request.monthlyAmount().signum() < 0) {
            throw new IllegalArgumentException("Monthly amount cannot be negative");
        }
        if (request.monthlyAmount().compareTo(MAXIMUM_MONTHLY_AMOUNT) > 0) {
            throw new IllegalArgumentException("Monthly amount is too large");
        }
        Segment segment = segmentRepository.findById(segmentId)
                .orElseThrow(() -> new FileNotFoundException("This segment does not exist"));
        LocalDate startMonth = request.startMonth().atDay(1);
        BigDecimal amount = request.monthlyAmount().setScale(2, RoundingMode.HALF_UP);

        SegmentBudget budget = segmentBudgetRepository.findBySegment_IdAndStartMonth(segmentId, startMonth)
                .orElseGet(() -> new SegmentBudget(segment, amount, startMonth));
        budget.setMonthlyAmount(amount);
        return BudgetResponse.from(segmentBudgetRepository.save(budget));
    }

    // After a merge the target's budget for each month is the two budgets added together. Budgets
    // run from their start month until the next change, so the combined budget is worked out at
    // every month where either one changes.
    @Transactional
    public void mergeBudgets(Segment source, Segment target) {
        List<SegmentBudget> sourceBudgets = segmentBudgetRepository.findAllBySegment_IdOrderByStartMonthAsc(source.getId());
        if (sourceBudgets.isEmpty()) {
            return;
        }
        List<SegmentBudget> targetBudgets = segmentBudgetRepository.findAllBySegment_IdOrderByStartMonthAsc(target.getId());
        TreeSet<LocalDate> changeMonths = new TreeSet<>();
        sourceBudgets.forEach(budget -> changeMonths.add(budget.getStartMonth()));
        targetBudgets.forEach(budget -> changeMonths.add(budget.getStartMonth()));

        Map<LocalDate, BigDecimal> combined = new LinkedHashMap<>();
        for (LocalDate month : changeMonths) {
            combined.put(month, amountAt(sourceBudgets, month).add(amountAt(targetBudgets, month)));
        }
        segmentBudgetRepository.deleteAll(sourceBudgets);
        segmentBudgetRepository.flush();
        // A target row whose amount doesn't change keeps how it was entered, such as £1,200 a year.
        for (Map.Entry<LocalDate, BigDecimal> entry : combined.entrySet()) {
            Optional<SegmentBudget> existing = segmentBudgetRepository.findBySegment_IdAndStartMonth(target.getId(), entry.getKey());
            if (existing.isPresent() && existing.get().getMonthlyAmount().compareTo(entry.getValue()) == 0) {
                continue;
            }
            SegmentBudget budget = existing.orElseGet(() -> new SegmentBudget(target, entry.getValue(), entry.getKey()));
            budget.setMonthlyAmount(entry.getValue());
            segmentBudgetRepository.save(budget);
        }
    }

    private BigDecimal amountAt(List<SegmentBudget> budgets, LocalDate month) {
        BigDecimal amount = BigDecimal.ZERO;
        for (SegmentBudget budget : budgets) {
            if (!budget.getStartMonth().isAfter(month)) {
                amount = budget.getMonthlyAmount();
            }
        }
        return amount;
    }

    @Transactional
    public void deleteBudgets(int segmentId) {
        segmentBudgetRepository.deleteAllBySegment_Id(segmentId);
    }
}
