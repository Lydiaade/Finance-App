package com.dto.response;

import com.dto.PayeeMatchType;
import com.dto.PayeeSegmentRule;

// timesUsed: transactions this rule matches (as the winning rule) that are in its segment.
public record PayeeRuleResponse(int id, String pattern, String segment, PayeeMatchType matchType, int timesUsed) {

    public static PayeeRuleResponse from(PayeeSegmentRule rule) {
        return from(rule, 0);
    }

    public static PayeeRuleResponse from(PayeeSegmentRule rule, int timesUsed) {
        return new PayeeRuleResponse(rule.getId(), rule.getPaid_to(), rule.getSegment(), rule.getMatchType(), timesUsed);
    }
}
