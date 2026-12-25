package com.dto.response;

import java.math.BigDecimal;
import java.util.List;

// A segment's spending in each month of a year (null for none) and over the year.
public record YearSegmentSpendingResponse(String segmentName, BigDecimal total, List<BigDecimal> months) {
}
