package com.service;

import com.dto.PayeeMatchType;
import com.dto.PayeeSegmentRule;
import com.dto.Segment;
import com.dto.Transaction;
import com.dto.request.NewPayeeRuleRequest;
import com.dto.request.UpdatePayeeRuleRequest;
import com.dto.response.NewPayeeRuleResponse;
import com.dto.response.PayeeRulePreviewResponse;
import com.dto.response.PayeeRuleResponse;
import com.helper.PayeeRuleMatcher;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.SegmentRepository;
import com.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Lists, edits and deletes payee rules, and adds "contains" rules. Exact rules are created by
// changing a transaction's segment.
@Service
public class PayeeRuleService {

    private static final String UNDEFINED_SEGMENT_NAME = "Undefined";
    private static final int MINIMUM_PATTERN_LENGTH = 3;

    @Autowired
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    // Every rule, exact and contains, sorted by pattern, with how many transactions each one covers.
    @Transactional(readOnly = true)
    public List<PayeeRuleResponse> getRules() {
        List<PayeeSegmentRule> rules = payeeSegmentRuleRepository.findAll();
        Map<Integer, Integer> timesUsed = countTimesUsed(rules);
        List<PayeeRuleResponse> responses = new ArrayList<>();
        for (PayeeSegmentRule rule : rules) {
            responses.add(PayeeRuleResponse.from(rule, timesUsed.getOrDefault(rule.getId(), 0)));
        }
        responses.sort(Comparator.comparing(PayeeRuleResponse::pattern, String.CASE_INSENSITIVE_ORDER));
        return responses;
    }

    // Changes a rule's pattern or segment. Transactions already categorised are left as they are.
    @Transactional
    public PayeeRuleResponse updateRule(int id, UpdatePayeeRuleRequest request) throws FileNotFoundException {
        PayeeSegmentRule rule = payeeSegmentRuleRepository.findById(id)
                .orElseThrow(() -> new FileNotFoundException("This rule does not exist"));
        String pattern = rule.getMatchType() == PayeeMatchType.CONTAINS
                ? validatePattern(request.pattern())
                : validateExactPayee(request.pattern());
        Segment segment = findSegment(request.segment());

        for (PayeeSegmentRule other : payeeSegmentRuleRepository.findAllByMatchType(rule.getMatchType())) {
            boolean samePattern = rule.getMatchType() == PayeeMatchType.CONTAINS
                    ? other.getPaid_to().equalsIgnoreCase(pattern)
                    : other.getPaid_to().equals(pattern);
            if (other.getId() != id && samePattern) {
                throw new IllegalArgumentException("There's already a rule for " + pattern);
            }
        }
        if (rule.getMatchType() == PayeeMatchType.EXACT) {
            // Rules saved before match types existed have a null type; this lookup also finds those.
            payeeSegmentRuleRepository.findByPaidTo(pattern)
                    .filter(other -> other.getId() != id)
                    .ifPresent(other -> {
                        throw new IllegalArgumentException("There's already a rule for " + pattern);
                    });
        }

        rule.setPaid_to(pattern);
        rule.setSegment(segment.getName());
        rule = payeeSegmentRuleRepository.save(rule);
        return PayeeRuleResponse.from(rule, countTimesUsed(payeeSegmentRuleRepository.findAll()).getOrDefault(id, 0));
    }

    public PayeeRulePreviewResponse previewContainsRule(String pattern) {
        return new PayeeRulePreviewResponse(findUncategorisedMatches(validatePattern(pattern)).size());
    }

    // Saving a pattern that already has a rule (ignoring case) changes that rule's segment.
    // Only uncategorised transactions are updated, so earlier choices are never overwritten.
    @Transactional
    public NewPayeeRuleResponse createContainsRule(NewPayeeRuleRequest request) {
        String pattern = validatePattern(request.pattern());
        Segment segment = findSegment(request.segment());

        PayeeSegmentRule rule = null;
        for (PayeeSegmentRule existing : payeeSegmentRuleRepository.findAllByMatchType(PayeeMatchType.CONTAINS)) {
            if (existing.getPaid_to().equalsIgnoreCase(pattern)) {
                rule = existing;
            }
        }
        if (rule == null) {
            rule = new PayeeSegmentRule(pattern, segment.getName(), PayeeMatchType.CONTAINS);
        }
        rule.setSegment(segment.getName());
        rule = payeeSegmentRuleRepository.save(rule);

        int updatedCount = 0;
        if (request.applyToUncategorised()) {
            List<Transaction> matches = findUncategorisedMatches(pattern);
            for (Transaction transaction : matches) {
                transaction.setSegment(segment.getName());
                SegmentTypeRule.apply(transaction, null, segment);
            }
            transactionRepository.saveAll(matches);
            updatedCount = matches.size();
        }
        return new NewPayeeRuleResponse(PayeeRuleResponse.from(rule), updatedCount);
    }

    @Transactional
    public void deleteRule(int id) throws FileNotFoundException {
        PayeeSegmentRule rule = payeeSegmentRuleRepository.findById(id)
                .orElseThrow(() -> new FileNotFoundException("This rule does not exist"));
        payeeSegmentRuleRepository.delete(rule);
    }

    private Map<Integer, Integer> countTimesUsed(List<PayeeSegmentRule> rules) {
        Map<Integer, Integer> timesUsed = new HashMap<>();
        for (Transaction transaction : transactionRepository.findAll()) {
            PayeeRuleMatcher.findSegmentRule(rules, transaction.getPaid_to())
                    .filter(rule -> rule.getSegment().equalsIgnoreCase(transaction.getSegment()))
                    .ifPresent(rule -> timesUsed.merge(rule.getId(), 1, Integer::sum));
        }
        return timesUsed;
    }

    private Segment findSegment(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Segment is required");
        }
        return segmentRepository.findByNameIgnoreCase(name.trim())
                .orElseThrow(() -> new IllegalArgumentException("Choose an existing segment"));
    }

    private String validateExactPayee(String payee) {
        if (payee == null || payee.isBlank()) {
            throw new IllegalArgumentException("Enter the payee");
        }
        return payee.trim();
    }

    private String validatePattern(String pattern) {
        String trimmed = pattern == null ? "" : pattern.trim();
        if (trimmed.length() < MINIMUM_PATTERN_LENGTH) {
            throw new IllegalArgumentException("Enter at least " + MINIMUM_PATTERN_LENGTH + " characters");
        }
        return trimmed;
    }

    private List<Transaction> findUncategorisedMatches(String pattern) {
        List<Transaction> matches = new ArrayList<>();
        for (Transaction transaction : transactionRepository.findAllBySegment(UNDEFINED_SEGMENT_NAME)) {
            if (PayeeRuleMatcher.matches(pattern, transaction.getPaid_to())) {
                matches.add(transaction);
            }
        }
        return matches;
    }
}
