package com.dto.response;

import java.math.BigDecimal;

// budget is null when the segment has no budget this month. carriedOver is what was left (or
// overspent) in earlier budgeted months; it's zero when there is no budget.
public record SegmentBudgetLineResponse(
        Integer segmentId,
        String segmentName,
        BigDecimal actual,
        BigDecimal budget,
        BigDecimal carriedOver
) {
}
