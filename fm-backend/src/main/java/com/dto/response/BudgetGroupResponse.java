package com.dto.response;

import java.util.List;

public record BudgetGroupResponse(Integer groupId, String groupName, List<SegmentBudgetLineResponse> segments) {
}
