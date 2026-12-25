package com.dto.response;

import com.dto.BankAccount;
import com.dto.PayeeMatchType;
import com.dto.PayeeSegmentRule;

// timesUsed: transactions this rule matches (as the winning rule) that are in its segment, or for a
// rule moving money to an account, moves to that account. transferAccountId and
// transferAccountName are that account, or null for a segment rule.
public record PayeeRuleResponse(int id, String pattern, String segment, PayeeMatchType matchType, int timesUsed,
                                Integer transferAccountId, String transferAccountName) {

    public PayeeRuleResponse(int id, String pattern, String segment, PayeeMatchType matchType, int timesUsed) {
        this(id, pattern, segment, matchType, timesUsed, null, null);
    }

    public static PayeeRuleResponse from(PayeeSegmentRule rule) {
        return from(rule, 0);
    }

    public static PayeeRuleResponse from(PayeeSegmentRule rule, int timesUsed) {
        BankAccount account = rule.getTransferAccount();
        return new PayeeRuleResponse(rule.getId(), rule.getPaid_to(), rule.getSegment(), rule.getMatchType(), timesUsed,
                account == null ? null : account.getId(), account == null ? null : account.getName());
    }
}
