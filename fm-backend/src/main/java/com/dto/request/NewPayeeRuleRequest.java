package com.dto.request;

public record NewPayeeRuleRequest(String pattern, String segment, boolean applyToUncategorised) {
}
