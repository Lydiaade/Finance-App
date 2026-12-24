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
import java.util.List;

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

    @Transactional
    public void deleteBudgets(int segmentId) {
        segmentBudgetRepository.deleteAllBySegment_Id(segmentId);
    }
}
