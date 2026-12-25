package com.dto.response;

import java.time.YearMonth;
import java.util.List;

// "What's different": each segment against its average over the last 3 months, counted to the same
// day (throughDay; the whole month once it's over), biggest change first.
public record MonthDifferencesResponse(YearMonth month, int throughDay, boolean wholeMonth,
                                       List<SegmentDifferenceResponse> segments) {
}
