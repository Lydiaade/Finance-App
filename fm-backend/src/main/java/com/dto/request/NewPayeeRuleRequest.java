package com.dto.request;

// transferAccountId set makes the payee's payments moves to that account; segment is then ignored.
public record NewPayeeRuleRequest(String pattern, String segment, boolean applyToUncategorised, Integer transferAccountId) {

    public NewPayeeRuleRequest(String pattern, String segment, boolean applyToUncategorised) {
        this(pattern, segment, applyToUncategorised, null);
    }
}
