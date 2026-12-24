package com.dto.response;

import com.dto.Segment;

public record MergeSegmentResponse(Segment segment, int movedTransactionCount, int movedRuleCount) {
}
