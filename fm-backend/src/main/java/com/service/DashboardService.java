package com.service;

import com.dto.BankAccountType;
import com.dto.BudgetPeriod;
import com.dto.Segment;
import com.dto.SegmentBudget;
import com.dto.SegmentGroup;
import com.dto.SegmentRole;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.response.BudgetGroupResponse;
import com.dto.response.TransactionRowResponse;
import com.dto.response.MonthSummaryResponse;
import com.dto.response.MonthlyDashboardResponse;
import com.dto.response.SegmentBudgetLineResponse;
import com.repository.FileUploadRepository;
import com.repository.SegmentBudgetRepository;
import com.repository.SegmentGroupRepository;
import com.repository.SegmentRepository;
import com.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

// Applies the money rules in docs/finance-rules.md to one calendar month across all accounts.
@Service
public class DashboardService {

    private static final String UNDEFINED_SEGMENT_NAME = "Undefined";
    private static final String UNCATEGORISED_LINE_NAME = "Uncategorised";
    private static final String UNGROUPED_NAME = "Ungrouped";

    private enum Bucket { TAKE_HOME, OTHER_INCOME, TITHE, SPENDING, SAVED }

    private record Contribution(Bucket bucket, BigDecimal amount) {
    }

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private SegmentGroupRepository segmentGroupRepository;

    @Autowired
    private SegmentBudgetRepository segmentBudgetRepository;

    @Autowired
    private SettingsService settingsService;

    @Autowired
    private FileUploadRepository fileUploadRepository;

    @Transactional(readOnly = true)
    public MonthlyDashboardResponse getMonth(YearMonth month) {
        List<Segment> segments = segmentRepository.findAll();
        Map<String, Segment> segmentsByName = new HashMap<>();
        segments.sort(Comparator.comparingInt(Segment::getId));
        for (Segment segment : segments) {
            segmentsByName.putIfAbsent(key(segment.getName()), segment);
        }
        Map<Integer, List<SegmentBudget>> budgetsBySegment = new HashMap<>();
        LocalDate from = month.atDay(1);
        for (SegmentBudget budget : segmentBudgetRepository.findAllByOrderBySegment_IdAscStartMonthAsc()) {
            budgetsBySegment.computeIfAbsent(budget.getSegment().getId(), id -> new ArrayList<>()).add(budget);
            if (budget.getStartMonth().isBefore(from)) {
                from = budget.getStartMonth();
            }
        }

        Map<Bucket, BigDecimal> totals = new EnumMap<>(Bucket.class);
        for (Bucket bucket : Bucket.values()) {
            totals.put(bucket, BigDecimal.ZERO);
        }
        // Spending, tithe and saved per segment name and month, for budget lines and carry-over.
        Map<String, Map<YearMonth, BigDecimal>> budgetedActuals = new HashMap<>();
        List<Transaction> uncategorised = new ArrayList<>();
        List<Transaction> typeChecks = new ArrayList<>();
        Map<String, String> displayNames = new HashMap<>();

        for (Transaction transaction : transactionRepository.findAllWithAccountByDateBetween(from, month.atEndOfMonth())) {
            YearMonth transactionMonth = YearMonth.from(transaction.getDate());
            // A move between your accounts counts by the two account types, has no segment and
            // isn't waiting to be categorised.
            if (transaction.isMove()) {
                BigDecimal saved = MoveRules.saved(transaction);
                if (transactionMonth.equals(month) && saved.signum() != 0) {
                    totals.merge(Bucket.SAVED, saved, BigDecimal::add);
                }
                continue;
            }
            Optional<Contribution> contribution = classify(transaction, segmentsByName);
            if (contribution.isPresent() && contribution.get().bucket() != Bucket.TAKE_HOME
                    && contribution.get().bucket() != Bucket.OTHER_INCOME) {
                budgetedActuals.computeIfAbsent(key(transaction.getSegment()), name -> new HashMap<>())
                        .merge(transactionMonth, contribution.get().amount(), BigDecimal::add);
                displayNames.putIfAbsent(key(transaction.getSegment()), transaction.getSegment());
            }
            if (transactionMonth.equals(month)) {
                contribution.ifPresent(c -> totals.merge(c.bucket(), c.amount(), BigDecimal::add));
                if (UNDEFINED_SEGMENT_NAME.equalsIgnoreCase(transaction.getSegment())) {
                    uncategorised.add(transaction);
                }
                if (shouldBeTransfer(transaction, segmentsByName)) {
                    typeChecks.add(transaction);
                }
            }
        }
        Comparator<Transaction> byDate = Comparator.comparing(Transaction::getDate).thenComparing(Transaction::getId);
        uncategorised.sort(byDate);
        typeChecks.sort(byDate);

        return new MonthlyDashboardResponse(
                month,
                summarise(totals),
                withCarryOverSetting(buildGroups(month, segments, budgetsBySegment, budgetedActuals, displayNames)),
                uncategorised.stream().map(TransactionRowResponse::from).toList(),
                typeChecks.stream().map(TransactionRowResponse::from).toList(),
                fileUploadRepository.findLatestUploadedAt().map(LocalDateTime::toLocalDate).orElse(null));
    }

    // Moves to savings and card payments only work out right as transfers; typed as spending or
    // income they'd be counted as that instead, so the dashboard lists them for checking.
    private boolean shouldBeTransfer(Transaction transaction, Map<String, Segment> segmentsByName) {
        if (transaction.getType() == TransactionType.TRANSFER) {
            return false;
        }
        SegmentRole role = roleOf(transaction, segmentsByName);
        return role == SegmentRole.SAVINGS || role == SegmentRole.TRANSFER_ONLY;
    }

    // With carry-over turned off in the settings, each month's budget stands on its own.
    private List<BudgetGroupResponse> withCarryOverSetting(List<BudgetGroupResponse> groups) {
        if (settingsService.getSettings().isCarryOverBudgets()) {
            return groups;
        }
        return groups.stream()
                .map(group -> new BudgetGroupResponse(group.groupId(), group.groupName(), group.segments().stream()
                        .map(line -> new SegmentBudgetLineResponse(line.segmentId(), line.segmentName(), line.role(),
                                line.actual(), line.budget(), BigDecimal.ZERO, line.setAside()))
                        .toList()))
                .toList();
    }

    // Each month's totals between two months, worked out as the month screen does, from transactions
    // loaded once rather than once per month. Transactions outside the months are ignored.
    @Transactional(readOnly = true)
    public Map<YearMonth, MonthSummaryResponse> monthSummaries(YearMonth first, YearMonth last, List<Transaction> transactions) {
        Map<String, Segment> segmentsByName = segmentsByName();
        Map<YearMonth, Map<Bucket, BigDecimal>> totalsByMonth = new TreeMap<>();
        for (YearMonth month = first; !month.isAfter(last); month = month.plusMonths(1)) {
            Map<Bucket, BigDecimal> totals = new EnumMap<>(Bucket.class);
            for (Bucket bucket : Bucket.values()) {
                totals.put(bucket, BigDecimal.ZERO);
            }
            totalsByMonth.put(month, totals);
        }
        for (Transaction transaction : transactions) {
            Map<Bucket, BigDecimal> totals = totalsByMonth.get(YearMonth.from(transaction.getDate()));
            if (totals == null) {
                continue;
            }
            if (transaction.isMove()) {
                totals.merge(Bucket.SAVED, MoveRules.saved(transaction), BigDecimal::add);
            } else {
                classify(transaction, segmentsByName).ifPresent(c -> totals.merge(c.bucket(), c.amount(), BigDecimal::add));
            }
        }
        Map<YearMonth, MonthSummaryResponse> summaries = new LinkedHashMap<>();
        totalsByMonth.forEach((month, totals) -> summaries.put(month, summarise(totals)));
        return summaries;
    }

    // Spending per segment and month, as the month screen counts it.
    @Transactional(readOnly = true)
    public Map<String, Map<YearMonth, BigDecimal>> spendingBySegmentAndMonth(List<Transaction> transactions) {
        Map<String, Segment> segmentsByName = segmentsByName();
        Map<String, Map<YearMonth, BigDecimal>> spending = new LinkedHashMap<>();
        for (Transaction transaction : transactions) {
            spendingOf(transaction, segmentsByName).ifPresent(amount -> spending
                    .computeIfAbsent(displayName(transaction, segmentsByName), name -> new HashMap<>())
                    .merge(YearMonth.from(transaction.getDate()), amount, BigDecimal::add));
        }
        return spending;
    }

    // Each month's spending budgets added up, without money carried over from earlier months.
    @Transactional(readOnly = true)
    public Map<YearMonth, BigDecimal> spendingBudgetTotals(YearMonth first, YearMonth last) {
        Map<Integer, List<SegmentBudget>> budgetsBySegment = new HashMap<>();
        for (SegmentBudget budget : segmentBudgetRepository.findAllByOrderBySegment_IdAscStartMonthAsc()) {
            budgetsBySegment.computeIfAbsent(budget.getSegment().getId(), id -> new ArrayList<>()).add(budget);
        }
        Set<SegmentRole> notSpending = Set.of(SegmentRole.TAKE_HOME_PAY, SegmentRole.OTHER_INCOME, SegmentRole.GIVING,
                SegmentRole.SAVINGS, SegmentRole.TRANSFER_ONLY);
        List<Segment> segments = segmentRepository.findAll();
        Map<YearMonth, BigDecimal> totals = new LinkedHashMap<>();
        for (YearMonth month = first; !month.isAfter(last); month = month.plusMonths(1)) {
            BigDecimal total = BigDecimal.ZERO;
            for (Segment segment : segments) {
                if (notSpending.contains(effectiveRole(segment))) {
                    continue;
                }
                BigDecimal budget = budgetFor(budgetsBySegment.getOrDefault(segment.getId(), List.of()), month);
                if (budget != null) {
                    total = total.add(budget);
                }
            }
            totals.put(month, total);
        }
        return totals;
    }

    // Spending per segment between two dates, as the month screen counts it: refunds and money paid
    // back reduce it. Segments are named as they're saved; "Uncategorised" for none.
    @Transactional(readOnly = true)
    public Map<String, BigDecimal> spendingBySegment(LocalDate from, LocalDate to) {
        Map<String, Segment> segmentsByName = segmentsByName();
        Map<String, BigDecimal> spending = new LinkedHashMap<>();
        for (Transaction transaction : transactionRepository.findAllWithAccountByDateBetween(from, to)) {
            spendingOf(transaction, segmentsByName)
                    .ifPresent(amount -> spending.merge(displayName(transaction, segmentsByName), amount, BigDecimal::add));
        }
        return spending;
    }

    // Who a segment's spending went to between two dates, largest first.
    @Transactional(readOnly = true)
    public Map<String, BigDecimal> spendingByPayee(LocalDate from, LocalDate to, String segmentName) {
        Map<String, Segment> segmentsByName = segmentsByName();
        Map<String, BigDecimal> payees = new HashMap<>();
        for (Transaction transaction : transactionRepository.findAllWithAccountByDateBetween(from, to)) {
            if (displayName(transaction, segmentsByName).equalsIgnoreCase(segmentName)) {
                spendingOf(transaction, segmentsByName).ifPresent(amount -> payees.merge(
                        Objects.toString(transaction.getPaid_to(), "Unknown payee"), amount, BigDecimal::add));
            }
        }
        Map<String, BigDecimal> sorted = new LinkedHashMap<>();
        payees.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return sorted;
    }

    private Optional<BigDecimal> spendingOf(Transaction transaction, Map<String, Segment> segmentsByName) {
        if (transaction.isMove()) {
            return Optional.empty();
        }
        return classify(transaction, segmentsByName)
                .filter(contribution -> contribution.bucket() == Bucket.SPENDING)
                .map(Contribution::amount);
    }

    private String displayName(Transaction transaction, Map<String, Segment> segmentsByName) {
        if (UNDEFINED_SEGMENT_NAME.equalsIgnoreCase(transaction.getSegment())) {
            return UNCATEGORISED_LINE_NAME;
        }
        Segment segment = segmentsByName.get(key(transaction.getSegment()));
        return segment != null ? segment.getName() : Objects.toString(transaction.getSegment(), UNCATEGORISED_LINE_NAME);
    }

    private Map<String, Segment> segmentsByName() {
        List<Segment> segments = segmentRepository.findAll();
        segments.sort(Comparator.comparingInt(Segment::getId));
        Map<String, Segment> segmentsByName = new HashMap<>();
        for (Segment segment : segments) {
            segmentsByName.putIfAbsent(key(segment.getName()), segment);
        }
        return segmentsByName;
    }

    // Tithe is kept apart from spending (rule 1). Money others pay back reduces spending (rule 2).
    // Only transfers into savings or investments count as saved (rule 3); they're counted on the
    // account the money left, so a move between two tracked accounts isn't counted twice.
    private Optional<Contribution> classify(Transaction transaction, Map<String, Segment> segmentsByName) {
        SegmentRole role = roleOf(transaction, segmentsByName);
        TransactionType type = transaction.getType();
        BigDecimal amount = transaction.getAmount();

        if (role == SegmentRole.GIVING && type != TransactionType.TRANSFER) {
            return Optional.of(new Contribution(Bucket.TITHE, amount.negate()));
        }
        switch (type) {
            case INCOME:
                if (role == SegmentRole.REPAYMENT) {
                    return Optional.of(new Contribution(Bucket.SPENDING, amount.negate()));
                }
                if (role == SegmentRole.TAKE_HOME_PAY) {
                    return Optional.of(new Contribution(Bucket.TAKE_HOME, amount));
                }
                return Optional.of(new Contribution(Bucket.OTHER_INCOME, amount));
            case SPENDING:
                return Optional.of(new Contribution(Bucket.SPENDING, amount.negate()));
            default:
                BankAccountType accountType = transaction.getAccount().getAccountType();
                boolean intoSavings = role == SegmentRole.SAVINGS
                        && (accountType == null || !accountType.holdsSavings());
                return intoSavings ? Optional.of(new Contribution(Bucket.SAVED, amount.negate())) : Optional.empty();
        }
    }

    // Null for "Undefined" or a segment name with no matching segment. A segment not yet given a
    // role (if the startup step hasn't run or failed) uses the role its name or group suggests.
    private SegmentRole roleOf(Transaction transaction, Map<String, Segment> segmentsByName) {
        Segment segment = segmentsByName.get(key(transaction.getSegment()));
        return segment == null ? null : effectiveRole(segment);
    }

    private SegmentRole effectiveRole(Segment segment) {
        return StartingSegments.effectiveRole(segment);
    }

    private MonthSummaryResponse summarise(Map<Bucket, BigDecimal> totals) {
        BigDecimal takeHomePay = totals.get(Bucket.TAKE_HOME);
        BigDecimal otherIncome = totals.get(Bucket.OTHER_INCOME);
        BigDecimal tithe = totals.get(Bucket.TITHE);
        BigDecimal spending = totals.get(Bucket.SPENDING);
        BigDecimal saved = totals.get(Bucket.SAVED);
        BigDecimal availableIncome = takeHomePay.add(otherIncome).subtract(tithe);
        BigDecimal leftOver = availableIncome.subtract(spending).subtract(saved);
        BigDecimal savingsRate = takeHomePay.signum() > 0 ? saved.divide(takeHomePay, 4, RoundingMode.HALF_UP) : null;
        return new MonthSummaryResponse(takeHomePay, otherIncome, tithe, availableIncome, spending, saved, leftOver, savingsRate);
    }

    // Every group in order, listing non-income segments that have a budget or any activity.
    // Ungrouped segments come last, then any other activity (such as a refund on an income
    // segment), so the lines always add up to spending, tithe and saved.
    private List<BudgetGroupResponse> buildGroups(YearMonth month, List<Segment> segments,
                                                  Map<Integer, List<SegmentBudget>> budgetsBySegment,
                                                  Map<String, Map<YearMonth, BigDecimal>> budgetedActuals,
                                                  Map<String, String> displayNames) {
        List<BudgetGroupResponse> groups = new ArrayList<>();
        for (SegmentGroup group : segmentGroupRepository.findAllByOrderByPositionAsc()) {
            List<SegmentBudgetLineResponse> lines = linesFor(month, segments, budgetsBySegment, budgetedActuals,
                    segment -> segment.getGroup() != null && segment.getGroup().getId() == group.getId());
            if (!lines.isEmpty()) {
                groups.add(new BudgetGroupResponse(group.getId(), group.getName(), lines));
            }
        }

        List<SegmentBudgetLineResponse> ungrouped = linesFor(month, segments, budgetsBySegment, budgetedActuals,
                segment -> segment.getGroup() == null);
        Set<String> listed = new HashSet<>();
        for (BudgetGroupResponse group : groups) {
            group.segments().forEach(line -> listed.add(key(line.segmentName())));
        }
        ungrouped.forEach(line -> listed.add(key(line.segmentName())));
        List<SegmentBudgetLineResponse> otherActivity = new ArrayList<>();
        for (Map.Entry<String, Map<YearMonth, BigDecimal>> entry : budgetedActuals.entrySet()) {
            BigDecimal actual = entry.getValue().getOrDefault(month, BigDecimal.ZERO);
            if (!listed.contains(entry.getKey()) && !key(UNDEFINED_SEGMENT_NAME).equals(entry.getKey()) && actual.signum() != 0) {
                otherActivity.add(new SegmentBudgetLineResponse(null, displayNames.get(entry.getKey()), null, actual, null, BigDecimal.ZERO));
            }
        }
        otherActivity.sort(Comparator.comparing(SegmentBudgetLineResponse::segmentName, String.CASE_INSENSITIVE_ORDER));
        ungrouped.addAll(otherActivity);

        BigDecimal uncategorisedActual = actualFor(budgetedActuals, UNDEFINED_SEGMENT_NAME, month);
        if (uncategorisedActual.signum() != 0) {
            ungrouped.add(new SegmentBudgetLineResponse(null, UNCATEGORISED_LINE_NAME, null, uncategorisedActual, null, BigDecimal.ZERO));
        }
        if (!ungrouped.isEmpty()) {
            groups.add(new BudgetGroupResponse(null, UNGROUPED_NAME, ungrouped));
        }
        return groups;
    }

    private List<SegmentBudgetLineResponse> linesFor(YearMonth month, List<Segment> segments,
                                                     Map<Integer, List<SegmentBudget>> budgetsBySegment,
                                                     Map<String, Map<YearMonth, BigDecimal>> budgetedActuals,
                                                     java.util.function.Predicate<Segment> inGroup) {
        List<SegmentBudgetLineResponse> lines = new ArrayList<>();
        for (Segment segment : segments) {
            SegmentRole role = effectiveRole(segment);
            boolean income = role == SegmentRole.TAKE_HOME_PAY || role == SegmentRole.OTHER_INCOME;
            if (income || !inGroup.test(segment)) {
                continue;
            }
            List<SegmentBudget> budgets = budgetsBySegment.getOrDefault(segment.getId(), List.of());
            BigDecimal actual = actualFor(budgetedActuals, segment.getName(), month);
            BigDecimal budget = budgetFor(budgets, month);
            if (budget == null && actual.signum() == 0) {
                continue;
            }
            BigDecimal carriedOver = budget == null ? BigDecimal.ZERO : carriedOver(budgets, budgetedActuals, segment.getName(), month);
            lines.add(new SegmentBudgetLineResponse(segment.getId(), segment.getName(), role, actual, budget, carriedOver,
                    segment.isSetAside()));
        }
        lines.sort(Comparator.comparing(SegmentBudgetLineResponse::segmentName, String.CASE_INSENSITIVE_ORDER));
        return lines;
    }

    // What's left (or overspent) from each earlier budgeted month adds up. A month with a £0
    // budget means budgeting stopped, so the carry-over starts again from zero after it.
    private BigDecimal carriedOver(List<SegmentBudget> budgets, Map<String, Map<YearMonth, BigDecimal>> budgetedActuals,
                                   String segmentName, YearMonth month) {
        BigDecimal carried = BigDecimal.ZERO;
        for (YearMonth earlier = YearMonth.from(budgets.get(0).getStartMonth()); earlier.isBefore(month); earlier = earlier.plusMonths(1)) {
            BigDecimal budget = budgetFor(budgets, earlier);
            if (budget == null) {
                carried = BigDecimal.ZERO;
            } else {
                carried = carried.add(budget).subtract(actualFor(budgetedActuals, segmentName, earlier));
            }
        }
        return carried;
    }

    // The latest budget that has started by this month, or null if none has or it is £0.
    private BigDecimal budgetFor(List<SegmentBudget> budgets, YearMonth month) {
        SegmentBudget inForce = null;
        for (SegmentBudget budget : budgets) {
            if (!YearMonth.from(budget.getStartMonth()).isAfter(month)) {
                inForce = budget;
            }
        }
        BigDecimal amount = inForce == null ? null : monthOfBudget(inForce, month);
        return amount == null || amount.signum() == 0 ? null : amount;
    }

    // A yearly budget's pennies are spread across its months, so each 12 months from its start add
    // up to the yearly amount exactly (£1,000 a year is £83.33 or £83.34 a month, not £83.33 every month).
    private BigDecimal monthOfBudget(SegmentBudget budget, YearMonth month) {
        if (budget.getPeriod() != BudgetPeriod.YEAR || budget.getEnteredAmount() == null) {
            return budget.getMonthlyAmount();
        }
        long monthOfYear = ChronoUnit.MONTHS.between(YearMonth.from(budget.getStartMonth()), month) % 12;
        BigDecimal yearly = budget.getEnteredAmount();
        BigDecimal upToThisMonth = yearly.multiply(BigDecimal.valueOf(monthOfYear + 1)).divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
        BigDecimal upToLastMonth = yearly.multiply(BigDecimal.valueOf(monthOfYear)).divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
        return upToThisMonth.subtract(upToLastMonth);
    }

    private BigDecimal actualFor(Map<String, Map<YearMonth, BigDecimal>> budgetedActuals, String segmentName, YearMonth month) {
        return budgetedActuals.getOrDefault(key(segmentName), Map.of()).getOrDefault(month, BigDecimal.ZERO);
    }

    private String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }
}
