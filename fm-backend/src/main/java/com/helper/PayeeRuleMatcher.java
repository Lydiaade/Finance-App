package com.helper;

import com.dto.PayeeMatchType;
import com.dto.PayeeSegmentRule;
import com.repository.PayeeSegmentRuleRepository;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class PayeeRuleMatcher {

    private PayeeRuleMatcher() {
    }

    // An exact rule for the payee wins. Otherwise the longest "contains" pattern found in the
    // payee wins, so "ASDA PETROL" beats "ASDA" for "ASDA PETROL 123".
    public static Optional<PayeeSegmentRule> findSegmentRule(PayeeSegmentRuleRepository repository, String paidTo) {
        if (paidTo == null) {
            return Optional.empty();
        }
        Optional<PayeeSegmentRule> exact = repository.findByPaidTo(paidTo);
        if (exact.isPresent()) {
            return exact;
        }
        PayeeSegmentRule best = null;
        for (PayeeSegmentRule rule : repository.findAllByMatchType(PayeeMatchType.CONTAINS)) {
            if (matches(rule.getPaid_to(), paidTo)
                    && (best == null || rule.getPaid_to().length() > best.getPaid_to().length())) {
                best = rule;
            }
        }
        return Optional.ofNullable(best);
    }

    // The same choice as above, from rules already loaded.
    public static Optional<PayeeSegmentRule> findSegmentRule(List<PayeeSegmentRule> rules, String paidTo) {
        if (paidTo == null) {
            return Optional.empty();
        }
        PayeeSegmentRule best = null;
        for (PayeeSegmentRule rule : rules) {
            if (rule.getMatchType() == PayeeMatchType.EXACT && paidTo.equals(rule.getPaid_to())) {
                return Optional.of(rule);
            }
            if (rule.getMatchType() == PayeeMatchType.CONTAINS && matches(rule.getPaid_to(), paidTo)
                    && (best == null || rule.getPaid_to().length() > best.getPaid_to().length())) {
                best = rule;
            }
        }
        return Optional.ofNullable(best);
    }

    public static boolean matches(String pattern, String paidTo) {
        return paidTo != null && paidTo.toUpperCase(Locale.ROOT).contains(pattern.toUpperCase(Locale.ROOT));
    }
}
