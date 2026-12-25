package com.dto.response;

import java.math.BigDecimal;

// One segment's spending this month against its usual spending by the same day.
public record SegmentDifferenceResponse(String segmentName, BigDecimal actual, BigDecimal usual, BigDecimal difference) {
}
