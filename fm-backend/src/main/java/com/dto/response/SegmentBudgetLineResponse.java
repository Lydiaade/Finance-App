package com.dto.response;

import com.dto.SegmentRole;

import java.math.BigDecimal;

// budget is null when the segment has no budget this month. carriedOver is what was left (or
// overspent) in earlier budgeted months; it's zero when there is no budget. role is null for the
// Uncategorised line and for activity on segments that aren't listed. setAside marks a budget for a
// few payments (bills, holidays) rather than one spread through the month.
public record SegmentBudgetLineResponse(
        Integer segmentId,
        String segmentName,
        SegmentRole role,
        BigDecimal actual,
        BigDecimal budget,
        BigDecimal carriedOver,
        boolean setAside
) {

    public SegmentBudgetLineResponse(Integer segmentId, String segmentName, SegmentRole role, BigDecimal actual,
                                     BigDecimal budget, BigDecimal carriedOver) {
        this(segmentId, segmentName, role, actual, budget, carriedOver, false);
    }
}
