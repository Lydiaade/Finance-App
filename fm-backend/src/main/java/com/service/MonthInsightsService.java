package com.service;

import com.dto.response.MonthDifferencesResponse;
import com.dto.response.PayeeSpendingResponse;
import com.dto.response.SegmentDifferenceResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// What's different about a month: each segment's spending so far against its usual spending by the
// same day, averaged over the 3 months before. A finished month is compared whole.
@Service
public class MonthInsightsService {

    private static final int USUAL_MONTHS = 3;
    private static final ZoneId UK = ZoneId.of("Europe/London");

    @Autowired
    private DashboardService dashboardService;

    @Transactional(readOnly = true)
    public MonthDifferencesResponse getDifferences(YearMonth month) {
        LocalDate today = LocalDate.now(UK);
        YearMonth thisMonth = YearMonth.from(today);
        boolean wholeMonth = month.isBefore(thisMonth);
        int throughDay = wholeMonth ? month.lengthOfMonth() : month.equals(thisMonth) ? today.getDayOfMonth() : 0;
        if (throughDay == 0) {
            return new MonthDifferencesResponse(month, 0, false, List.of());
        }

        Map<String, BigDecimal> actual = dashboardService.spendingBySegment(month.atDay(1), month.atDay(throughDay));
        Map<String, BigDecimal> usualTotal = new HashMap<>();
        for (int i = 1; i <= USUAL_MONTHS; i++) {
            YearMonth earlier = month.minusMonths(i);
            LocalDate end = earlier.atDay(Math.min(throughDay, earlier.lengthOfMonth()));
            dashboardService.spendingBySegment(earlier.atDay(1), end)
                    .forEach((segment, amount) -> usualTotal.merge(segment, amount, BigDecimal::add));
        }

        Set<String> segments = new LinkedHashSet<>(actual.keySet());
        segments.addAll(usualTotal.keySet());
        List<SegmentDifferenceResponse> differences = new ArrayList<>();
        for (String segment : segments) {
            BigDecimal spent = actual.getOrDefault(segment, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal usual = usualTotal.getOrDefault(segment, BigDecimal.ZERO)
                    .divide(BigDecimal.valueOf(USUAL_MONTHS), 2, RoundingMode.HALF_UP);
            if (spent.signum() != 0 || usual.signum() != 0) {
                differences.add(new SegmentDifferenceResponse(segment, spent, usual, spent.subtract(usual)));
            }
        }
        differences.sort(Comparator.comparing((SegmentDifferenceResponse line) -> line.difference().abs()).reversed()
                .thenComparing(SegmentDifferenceResponse::segmentName, String.CASE_INSENSITIVE_ORDER));
        return new MonthDifferencesResponse(month, throughDay, wholeMonth, differences);
    }

    // Who a segment's spending went to this month, largest first.
    @Transactional(readOnly = true)
    public List<PayeeSpendingResponse> getPayees(YearMonth month, String segmentName) {
        if (segmentName == null || segmentName.isBlank()) {
            throw new IllegalArgumentException("Choose a segment");
        }
        List<PayeeSpendingResponse> payees = new ArrayList<>();
        dashboardService.spendingByPayee(month.atDay(1), month.atEndOfMonth(), segmentName.trim())
                .forEach((payee, amount) -> payees.add(new PayeeSpendingResponse(payee, amount.setScale(2, RoundingMode.HALF_UP))));
        return payees;
    }
}
