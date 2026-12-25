package com.service;

import com.dto.PayeeMatchType;
import com.dto.PayeeSegmentRule;
import com.dto.Segment;
import com.dto.Transaction;
import com.dto.request.NewPayeeRuleRequest;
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
import java.util.List;

// Manages "contains" payee rules. Exact rules are still created by editing a transaction's segment.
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

    public List<PayeeRuleResponse> getContainsRules() {
        List<PayeeRuleResponse> rules = new ArrayList<>();
        for (PayeeSegmentRule rule : payeeSegmentRuleRepository.findAllByMatchType(PayeeMatchType.CONTAINS)) {
            rules.add(PayeeRuleResponse.from(rule));
        }
        return rules;
    }

    public PayeeRulePreviewResponse previewContainsRule(String pattern) {
        return new PayeeRulePreviewResponse(findUncategorisedMatches(validatePattern(pattern)).size());
    }

    // Saving a pattern that already has a rule (ignoring case) changes that rule's segment.
    // Only uncategorised transactions are updated, so earlier choices are never overwritten.
    @Transactional
    public NewPayeeRuleResponse createContainsRule(NewPayeeRuleRequest request) {
        String pattern = validatePattern(request.pattern());
        if (request.segment() == null || request.segment().isBlank()) {
            throw new IllegalArgumentException("Segment is required");
        }
        Segment segment = segmentRepository.findByNameIgnoreCase(request.segment().trim())
                .orElseThrow(() -> new IllegalArgumentException("Choose an existing segment"));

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
    public void deleteContainsRule(int id) throws FileNotFoundException {
        PayeeSegmentRule rule = payeeSegmentRuleRepository.findById(id)
                .filter(found -> found.getMatchType() == PayeeMatchType.CONTAINS)
                .orElseThrow(() -> new FileNotFoundException("This rule does not exist"));
        payeeSegmentRuleRepository.delete(rule);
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
