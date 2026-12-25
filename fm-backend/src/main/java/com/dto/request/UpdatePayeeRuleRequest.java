package com.dto.request;

// transferAccountId set makes the payee's payments moves to that account; segment is then ignored.
public record UpdatePayeeRuleRequest(String pattern, String segment, Integer transferAccountId) {

    public UpdatePayeeRuleRequest(String pattern, String segment) {
        this(pattern, segment, null);
    }
}
