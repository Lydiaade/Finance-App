package com.dto.response;

import com.dto.PayeeSegmentRule;

public record PayeeRuleResponse(int id, String pattern, String segment) {

    public static PayeeRuleResponse from(PayeeSegmentRule rule) {
        return new PayeeRuleResponse(rule.getId(), rule.getPaid_to(), rule.getSegment());
    }
}
