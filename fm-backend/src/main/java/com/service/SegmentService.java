package com.service;

import com.dto.PayeeSegmentRule;
import com.dto.Segment;
import com.dto.SegmentBudget;
import com.dto.SegmentGroup;
import com.dto.SegmentRole;
import com.dto.Transaction;
import com.dto.response.MergePreviewResponse;
import com.dto.response.SegmentTransactionCountResponse;
import com.dto.response.MergeSegmentResponse;
import com.dto.response.RenameSegmentResponse;
import com.dto.response.SegmentUsageResponse;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.SegmentBudgetRepository;
import com.repository.SegmentGroupRepository;
import com.repository.SegmentRepository;
import com.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class SegmentService {


    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Autowired
    private SegmentGroupRepository segmentGroupRepository;

    @Autowired
    private SegmentBudgetRepository segmentBudgetRepository;

    @Autowired
    private BudgetService budgetService;

    // Runs while no groups exist, which in practice means once, on the first startup, so segments
    // the user later renames or deletes don't come back (unless every group is deleted). Reuses
    // existing segments by name (ignoring case) and puts them into their group.
    @Transactional
    public void ensureStartingSegments() {
        if (segmentGroupRepository.count() > 0) {
            return;
        }
        int position = 0;
        for (Map.Entry<String, List<StartingSegments.StartingSegment>> entry : StartingSegments.GROUPS.entrySet()) {
            SegmentGroup group = segmentGroupRepository.save(new SegmentGroup(entry.getKey(), position++));
            for (StartingSegments.StartingSegment starting : entry.getValue()) {
                Segment segment = segmentRepository.findAllByNameIgnoreCaseOrderByIdAsc(starting.name()).stream()
                        .findFirst()
                        .orElseGet(() -> new Segment(starting.name(), starting.role()));
                // Only runs on first startup, before anyone can have chosen a role for this segment.
                if (segment.getGroup() == null) {
                    segment.setGroup(group);
                    segment.setRole(starting.role());
                    segmentRepository.save(segment);
                }
            }
        }
    }

    // Gives segments saved before roles existed a role, once, from their name or group. A role the
    // user has chosen is never changed.
    @Transactional
    public void assignMissingRoles() {
        for (Segment segment : segmentRepository.findAllByRoleIsNull()) {
            String groupName = segment.getGroup() == null ? null : segment.getGroup().getName();
            segment.setRole(StartingSegments.inferRole(segment.getName(), groupName));
            segmentRepository.save(segment);
        }
    }

    @Transactional
    public Segment setSegmentRole(int segmentId, SegmentRole role) throws FileNotFoundException {
        if (role == null) {
            throw new IllegalArgumentException("Role is required");
        }
        Segment segment = getSegmentOrThrow(segmentId);
        segment.setRole(role);
        return segmentRepository.save(segment);
    }

    public Optional<Segment> findByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return segmentRepository.findAllByNameIgnoreCaseOrderByIdAsc(name.trim()).stream().findFirst();
    }

    public List<SegmentGroup> getGroups() {
        return segmentGroupRepository.findAllByOrderByPositionAsc();
    }

    @Transactional
    public Segment setSegmentGroup(int segmentId, Integer groupId) throws FileNotFoundException {
        Segment segment = getSegmentOrThrow(segmentId);
        if (groupId == null) {
            segment.setGroup(null);
        } else {
            SegmentGroup group = segmentGroupRepository.findById(groupId)
                    .orElseThrow(() -> new IllegalArgumentException("This group does not exist"));
            segment.setGroup(group);
            // A segment still on the default role takes the role its new group suggests, so a
            // segment moved into Giving counts as tithe. Any other role was chosen and is kept.
            if (segment.getRole() == SegmentRole.SPENDING) {
                segment.setRole(StartingSegments.inferRole(segment.getName(), group.getName()));
            }
        }
        return segmentRepository.save(segment);
    }

    public List<Segment> getAllSegments() {
        return segmentRepository.findAll();
    }

    // Every segment with its number of transactions, matching names ignoring case.
    @Transactional(readOnly = true)
    public List<SegmentTransactionCountResponse> getTransactionCounts() {
        Map<String, Long> countsByName = new HashMap<>();
        for (Object[] row : transactionRepository.countBySegmentName()) {
            if (row[0] != null) {
                countsByName.put((String) row[0], (Long) row[1]);
            }
        }
        List<SegmentTransactionCountResponse> counts = new ArrayList<>();
        for (Segment segment : segmentRepository.findAll()) {
            long count = countsByName.getOrDefault(segment.getName().toLowerCase(Locale.ROOT), 0L);
            counts.add(new SegmentTransactionCountResponse(segment.getId(), count));
        }
        return counts;
    }

    // The Segments page's add box: unlike getOrCreateSegment, an existing name is an error here.
    @Transactional
    public Segment addSegment(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Segment name is required");
        }
        String trimmed = name.trim();
        if (!segmentRepository.findAllByNameIgnoreCaseOrderByIdAsc(trimmed).isEmpty()) {
            throw new IllegalArgumentException("A segment named '" + trimmed + "' already exists");
        }
        return segmentRepository.save(new Segment(trimmed));
    }

    // What a merge would move, so it can be shown before confirming. monthlyBudget is the source's
    // budget this month, or null if it has none.
    public MergePreviewResponse previewMerge(int segmentId) throws FileNotFoundException {
        Segment segment = getSegmentOrThrow(segmentId);
        BigDecimal monthlyBudget = null;
        LocalDate thisMonth = YearMonth.now().atDay(1);
        for (SegmentBudget budget : segmentBudgetRepository.findAllBySegment_IdOrderByStartMonthAsc(segmentId)) {
            if (!budget.getStartMonth().isAfter(thisMonth)) {
                monthlyBudget = budget.getMonthlyAmount().signum() == 0 ? null : budget.getMonthlyAmount();
            }
        }
        return new MergePreviewResponse(
                (int) transactionRepository.countBySegmentIgnoreCase(segment.getName()),
                payeeSegmentRuleRepository.findAllBySegmentIgnoreCase(segment.getName()).size(),
                monthlyBudget);
    }

    // FM-19: backs the two "create inline" affordances (inline segment edit, AddTransactionForm's
    // "+ Add new segment"), which reuse an existing segment rather than rejecting the name.
    // Case-insensitive: typing "groceries" when "Groceries" already exists reuses the existing
    // row (and its stored casing) rather than creating a duplicate.
    public Segment getOrCreateSegment(String name) {
        // FM-19 review follow-up: trim before the dedup lookup/save so "Groceries " (trailing
        // whitespace) matches an existing "Groceries" row instead of creating a near-duplicate.
        String trimmedName = name.trim();
        return segmentRepository.findByNameIgnoreCase(trimmedName)
                .orElseGet(() -> segmentRepository.save(new Segment(trimmedName)));
    }

    // FM-19 follow-up (project-lead feedback on PR #30): read-only usage check backing a
    // confirmation modal shown before a user renames or deletes a segment that's actually in use.
    // Counts Transaction rows whose denormalized segment string exactly equals this segment's
    // name - zero side effects.
    public SegmentUsageResponse getSegmentUsage(int segmentId) throws FileNotFoundException {
        Segment segment = getSegmentOrThrow(segmentId);
        long count = transactionRepository.countBySegmentIgnoreCase(segment.getName());
        return new SegmentUsageResponse((int) count);
    }

    // FM-19 follow-up: cascading rename. Updates the Segment's own name, every Transaction.segment
    // value currently equal to the OLD name, and every PayeeSegmentRule.segment value currently
    // equal to the OLD name (so future CSV imports/manual adds relying on that rule keep pointing
    // at a segment name that still exists) - all atomically.
    // Rejects (400 via IllegalArgumentException) a rename that collides case-insensitively with a
    // DIFFERENT existing segment - merging two segments into one is materially bigger in scope than
    // a rename and isn't what was asked for; this is the safe default, flagged for confirmation.
    // A no-op rename (same name, or only a casing change on the segment being renamed itself) is
    // allowed through and still cascades the casing update.
    @Transactional
    public RenameSegmentResponse renameSegment(int segmentId, String newName) throws FileNotFoundException {
        if (newName == null || newName.isBlank()) {
            throw new IllegalArgumentException("Segment name is required");
        }
        String trimmedName = newName.trim();
        Segment segment = getSegmentOrThrow(segmentId);
        String oldName = segment.getName();

        segmentRepository.findByNameIgnoreCaseAndIdNot(trimmedName, segmentId)
                .ifPresent(other -> {
                    throw new IllegalArgumentException(
                            "A different segment named '" + other.getName() + "' already exists");
                });

        segment.setName(trimmedName);
        segment = segmentRepository.save(segment);

        List<Transaction> transactions = transactionRepository.findAllBySegmentIgnoreCase(oldName);
        for (Transaction transaction : transactions) {
            transaction.setSegment(trimmedName);
        }
        transactionRepository.saveAll(transactions);

        List<PayeeSegmentRule> rules = payeeSegmentRuleRepository.findAllBySegmentIgnoreCase(oldName);
        for (PayeeSegmentRule rule : rules) {
            rule.setSegment(trimmedName);
        }
        payeeSegmentRuleRepository.saveAll(rules);

        return new RenameSegmentResponse(segment, transactions.size(), rules.size());
    }

    // Only unused segments can be deleted, so transactions never silently become uncategorised;
    // a segment in use can be merged or archived instead. Its budgets and payee rules go with it.
    @Transactional
    public void deleteSegment(int segmentId) throws FileNotFoundException {
        Segment segment = getSegmentOrThrow(segmentId);
        long usage = transactionRepository.countBySegmentIgnoreCase(segment.getName());
        if (usage > 0) {
            throw new IllegalArgumentException("'" + segment.getName() + "' is used by " + usage + " transaction"
                    + (usage == 1 ? "" : "s") + ". Merge it into another segment or archive it instead.");
        }
        payeeSegmentRuleRepository.deleteAllBySegmentIgnoreCase(segment.getName());
        segmentBudgetRepository.deleteAllBySegment_Id(segmentId);
        segmentRepository.delete(segment);
    }

    // Moves the source's transactions, payee rules and budgets to the target, then deletes the
    // source. The target keeps its own name, group and role.
    @Transactional
    public MergeSegmentResponse mergeSegment(int sourceId, Integer targetId) throws FileNotFoundException {
        if (targetId == null) {
            throw new IllegalArgumentException("Choose a segment to merge into");
        }
        if (targetId == sourceId) {
            throw new IllegalArgumentException("A segment can't be merged into itself");
        }
        Segment source = getSegmentOrThrow(sourceId);
        Segment target = getSegmentOrThrow(targetId);
        if (target.isArchived()) {
            throw new IllegalArgumentException("Unarchive '" + target.getName() + "' before merging into it");
        }

        List<Transaction> transactions = transactionRepository.findAllBySegmentIgnoreCase(source.getName());
        for (Transaction transaction : transactions) {
            transaction.setSegment(target.getName());
        }
        transactionRepository.saveAll(transactions);

        List<PayeeSegmentRule> rules = payeeSegmentRuleRepository.findAllBySegmentIgnoreCase(source.getName());
        for (PayeeSegmentRule rule : rules) {
            rule.setSegment(target.getName());
        }
        payeeSegmentRuleRepository.saveAll(rules);

        budgetService.mergeBudgets(source, target);
        // The merged transactions still count towards the ISA allowance if they did before.
        // A set aside budget stays set aside.
        if (source.isCountsTowardsIsa() && !target.isCountsTowardsIsa()) {
            target.setCountsTowardsIsa(true);
            segmentRepository.save(target);
        }
        if (source.isSetAside() && !target.isSetAside()) {
            target.setSetAside(true);
            segmentRepository.save(target);
        }
        segmentRepository.delete(source);
        return new MergeSegmentResponse(target, transactions.size(), rules.size());
    }

    @Transactional
    public Segment setSetAside(int segmentId, boolean setAside) throws FileNotFoundException {
        Segment segment = getSegmentOrThrow(segmentId);
        segment.setSetAside(setAside);
        return segmentRepository.save(segment);
    }

    @Transactional
    public Segment setCountsTowardsIsa(int segmentId, boolean countsTowardsIsa) throws FileNotFoundException {
        Segment segment = getSegmentOrThrow(segmentId);
        segment.setCountsTowardsIsa(countsTowardsIsa);
        return segmentRepository.save(segment);
    }

    @Transactional
    public Segment setArchived(int segmentId, boolean archived) throws FileNotFoundException {
        Segment segment = getSegmentOrThrow(segmentId);
        segment.setArchived(archived);
        return segmentRepository.save(segment);
    }

    @Transactional
    public SegmentGroup createGroup(String name) {
        String trimmed = requireGroupName(name);
        segmentGroupRepository.findByNameIgnoreCase(trimmed).ifPresent(existing -> {
            throw new IllegalArgumentException("A group named '" + existing.getName() + "' already exists");
        });
        int position = segmentGroupRepository.findAllByOrderByPositionAsc().stream()
                .mapToInt(SegmentGroup::getPosition).max().orElse(-1) + 1;
        return segmentGroupRepository.save(new SegmentGroup(trimmed, position));
    }

    @Transactional
    public SegmentGroup renameGroup(int groupId, String name) throws FileNotFoundException {
        String trimmed = requireGroupName(name);
        SegmentGroup group = getGroupOrThrow(groupId);
        segmentGroupRepository.findByNameIgnoreCaseAndIdNot(trimmed, groupId).ifPresent(existing -> {
            throw new IllegalArgumentException("A group named '" + existing.getName() + "' already exists");
        });
        group.setName(trimmed);
        return segmentGroupRepository.save(group);
    }

    // Swaps the group with its neighbour; moving the first group up or the last down does nothing.
    @Transactional
    public List<SegmentGroup> moveGroup(int groupId, String direction) throws FileNotFoundException {
        if (!"up".equals(direction) && !"down".equals(direction)) {
            throw new IllegalArgumentException("Direction must be up or down");
        }
        getGroupOrThrow(groupId);
        List<SegmentGroup> groups = new ArrayList<>(segmentGroupRepository.findAllByOrderByPositionAsc());
        int index = -1;
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i).getId() == groupId) {
                index = i;
            }
        }
        int other = "up".equals(direction) ? index - 1 : index + 1;
        if (other >= 0 && other < groups.size()) {
            groups.add(other, groups.remove(index));
            for (int i = 0; i < groups.size(); i++) {
                groups.get(i).setPosition(i);
            }
            segmentGroupRepository.saveAll(groups);
        }
        return segmentGroupRepository.findAllByOrderByPositionAsc();
    }

    @Transactional
    public void deleteGroup(int groupId) throws FileNotFoundException {
        SegmentGroup group = getGroupOrThrow(groupId);
        if (segmentRepository.countByGroup_Id(groupId) > 0) {
            throw new IllegalArgumentException("Move this group's segments to another group before deleting it");
        }
        segmentGroupRepository.delete(group);
    }

    private String requireGroupName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Group name is required");
        }
        return name.trim();
    }

    private SegmentGroup getGroupOrThrow(int groupId) throws FileNotFoundException {
        return segmentGroupRepository.findById(groupId)
                .orElseThrow(() -> new FileNotFoundException("This group does not exist"));
    }

    private Segment getSegmentOrThrow(int segmentId) throws FileNotFoundException {
        return segmentRepository.findById(segmentId)
                .orElseThrow(() -> new FileNotFoundException("This segment does not exist"));
    }
}
