package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.Transaction;
import com.dto.response.MonthSummaryResponse;
import com.dto.response.NetWorthChangeResponse;
import com.dto.response.YearAccountResponse;
import com.dto.response.YearDashboardResponse;
import com.dto.response.YearSegmentSpendingResponse;
import com.repository.AccountRepository;
import com.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The year view: twelve months of balances, totals and spending, from one load of the transactions.
@Service
public class YearService {

    private static final int MONTHS = 12;
    private static final ZoneId UK = ZoneId.of("Europe/London");

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private FinanceManagerService financeManagerService;

    @Autowired
    private DashboardService dashboardService;

    @Transactional(readOnly = true)
    public YearDashboardResponse getYear(YearMonth start) {
        return getYear(start, LocalDate.now(UK));
    }

    @Transactional(readOnly = true)
    public YearDashboardResponse getYear(YearMonth start, LocalDate today) {
        YearMonth last = start.plusMonths(MONTHS - 1);
        YearMonth thisMonth = YearMonth.from(today);
        List<YearMonth> months = new ArrayList<>();
        for (int i = 0; i < MONTHS; i++) {
            months.add(start.plusMonths(i));
        }
        int monthsSoFar = (int) Math.max(0, Math.min(MONTHS, ChronoUnit.MONTHS.between(start, thisMonth) + 1));

        List<Transaction> allTransactions = transactionRepository.findAll();
        Map<Integer, List<Transaction>> transactionsByAccount = new HashMap<>();
        List<Transaction> yearTransactions = new ArrayList<>();
        for (Transaction transaction : allTransactions) {
            transactionsByAccount.computeIfAbsent(transaction.getAccount().getId(), id -> new ArrayList<>()).add(transaction);
            YearMonth month = YearMonth.from(transaction.getDate());
            if (!month.isBefore(start) && !month.isAfter(last)) {
                yearTransactions.add(transaction);
            }
        }

        List<YearAccountResponse> accounts = new ArrayList<>();
        for (BankAccount account : accountRepository.findAll(Sort.by("id"))) {
            accounts.add(accountYear(account, transactionsByAccount.getOrDefault(account.getId(), List.of()),
                    months, monthsSoFar, start, thisMonth));
        }

        Map<YearMonth, MonthSummaryResponse> summaries = dashboardService.monthSummaries(start, last, yearTransactions);
        List<MonthSummaryResponse> monthTotals = new ArrayList<>(summaries.values());
        MonthSummaryResponse summary = addUp(monthTotals.subList(0, monthsSoFar));
        BigDecimal spendingBudget = BigDecimal.ZERO;
        if (monthsSoFar > 0) {
            for (BigDecimal budget : dashboardService.spendingBudgetTotals(start, start.plusMonths(monthsSoFar - 1)).values()) {
                spendingBudget = spendingBudget.add(budget);
            }
        }

        BigDecimal netWorthStart = null;
        BigDecimal netWorthEnd = null;
        BigDecimal netWorthChange = null;
        for (YearAccountResponse account : accounts) {
            if (account.startBalance() != null) {
                netWorthStart = add(netWorthStart, account.startBalance());
            }
            if (account.endBalance() != null) {
                netWorthEnd = add(netWorthEnd, account.endBalance());
            }
            if (account.change() != null) {
                netWorthChange = add(netWorthChange, account.change());
            }
        }

        return new YearDashboardResponse(start, months, monthsSoFar, accounts, netWorthStart, netWorthEnd, netWorthChange,
                changes(netWorthChange, summary, accounts), monthTotals, summary,
                spendingBudget.signum() == 0 ? null : spendingBudget,
                segments(dashboardService.spendingBySegmentAndMonth(yearTransactions), months));
    }

    private YearAccountResponse accountYear(BankAccount account, List<Transaction> transactions, List<YearMonth> months,
                                            int monthsSoFar, YearMonth start, YearMonth thisMonth) {
        List<BalanceAnchor> anchors = financeManagerService.anchorsFor(account);
        List<BigDecimal> balances = new ArrayList<>();
        for (int i = 0; i < MONTHS; i++) {
            YearMonth month = months.get(i);
            if (i >= monthsSoFar) {
                balances.add(null);
            } else if (month.equals(thisMonth)) {
                balances.add(todaysBalance(anchors, transactions));
            } else {
                balances.add(balanceAt(month.atEndOfMonth(), anchors, transactions));
            }
        }
        BigDecimal startBalance = monthsSoFar == 0 ? null : balanceAt(start.atDay(1).minusDays(1), anchors, transactions);
        BigDecimal endBalance = monthsSoFar == 0 ? null : balances.get(monthsSoFar - 1);
        BigDecimal change = startBalance == null || endBalance == null ? null : endBalance.subtract(startBalance);
        boolean owed = account.getAccountType() == BankAccountType.CREDIT_CARD || account.getAccountType() == BankAccountType.LOAN;
        return new YearAccountResponse(account.getId(), account.getName(), account.getAccountType(), owed,
                balances, startBalance, endBalance, change);
    }

    // As the Accounts screen works it out: the latest balance known, plus every transaction after it.
    private BigDecimal todaysBalance(List<BalanceAnchor> anchors, List<Transaction> transactions) {
        BalanceAnchor latest = anchors.get(anchors.size() - 1);
        BigDecimal balance = latest.amount();
        for (Transaction transaction : transactions) {
            if (latest.date() == null || transaction.getDate().isAfter(latest.date())) {
                balance = balance.add(transaction.getAmount());
            }
        }
        return balance;
    }

    // The balance at the end of a day, from the nearest balance known: one on or before the day plus
    // the transactions since, or one after it minus the transactions between. Null before the
    // account's first balance or transaction, since there's nothing to work it out from.
    BigDecimal balanceAt(LocalDate day, List<BalanceAnchor> anchors, List<Transaction> transactions) {
        LocalDate firstKnown = null;
        for (BalanceAnchor anchor : anchors) {
            if (anchor.date() != null && (firstKnown == null || anchor.date().isBefore(firstKnown))) {
                firstKnown = anchor.date();
            }
        }
        for (Transaction transaction : transactions) {
            if (firstKnown == null || transaction.getDate().isBefore(firstKnown)) {
                firstKnown = transaction.getDate();
            }
        }
        if (firstKnown == null || day.isBefore(firstKnown)) {
            return null;
        }

        BalanceAnchor before = null;
        BalanceAnchor after = null;
        for (BalanceAnchor anchor : anchors) {
            if (anchor.date() == null || !anchor.date().isAfter(day)) {
                before = anchor;
            } else if (after == null) {
                after = anchor;
            }
        }
        boolean useAfter = after != null && (before == null || before.date() == null
                || ChronoUnit.DAYS.between(day, after.date()) < ChronoUnit.DAYS.between(before.date(), day));
        if (useAfter) {
            BigDecimal balance = after.amount();
            for (Transaction transaction : transactions) {
                if (transaction.getDate().isAfter(day) && !transaction.getDate().isAfter(after.date())) {
                    balance = balance.subtract(transaction.getAmount());
                }
            }
            return balance;
        }
        BigDecimal balance = before.amount();
        for (Transaction transaction : transactions) {
            boolean afterAnchor = before.date() == null || transaction.getDate().isAfter(before.date());
            if (afterAnchor && !transaction.getDate().isAfter(day)) {
                balance = balance.add(transaction.getAmount());
            }
        }
        return balance;
    }

    // Left over and saved come from the money bar; each loan's change is its own line; whatever's left
    // of the change is pensions, interest and growth (and anything not imported).
    private List<NetWorthChangeResponse> changes(BigDecimal netWorthChange, MonthSummaryResponse summary,
                                                 List<YearAccountResponse> accounts) {
        List<NetWorthChangeResponse> changes = new ArrayList<>();
        if (netWorthChange == null) {
            return changes;
        }
        changes.add(new NetWorthChangeResponse("Left over from your pay", summary.leftOver()));
        changes.add(new NetWorthChangeResponse("Moved into savings and ISAs", summary.saved()));
        BigDecimal explained = summary.leftOver().add(summary.saved());
        for (YearAccountResponse account : accounts) {
            if (account.type() == BankAccountType.LOAN && account.change() != null && account.change().signum() != 0) {
                String direction = account.change().signum() > 0 ? " going down" : " going up";
                changes.add(new NetWorthChangeResponse(account.name() + direction, account.change()));
                explained = explained.add(account.change());
            }
        }
        changes.add(new NetWorthChangeResponse("Pension, interest and growth", netWorthChange.subtract(explained)));
        changes.removeIf(change -> change.amount().signum() == 0);
        return changes;
    }

    private List<YearSegmentSpendingResponse> segments(Map<String, Map<YearMonth, BigDecimal>> spending, List<YearMonth> months) {
        List<YearSegmentSpendingResponse> segments = new ArrayList<>();
        spending.forEach((name, byMonth) -> {
            List<BigDecimal> amounts = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (YearMonth month : months) {
                BigDecimal amount = byMonth.get(month);
                amounts.add(amount == null || amount.signum() == 0 ? null : amount);
                if (amount != null) {
                    total = total.add(amount);
                }
            }
            if (total.signum() != 0) {
                segments.add(new YearSegmentSpendingResponse(name, total, amounts));
            }
        });
        segments.sort(Comparator.comparing(YearSegmentSpendingResponse::total).reversed());
        return segments;
    }

    private MonthSummaryResponse addUp(List<MonthSummaryResponse> months) {
        BigDecimal takeHomePay = BigDecimal.ZERO;
        BigDecimal otherIncome = BigDecimal.ZERO;
        BigDecimal tithe = BigDecimal.ZERO;
        BigDecimal spending = BigDecimal.ZERO;
        BigDecimal saved = BigDecimal.ZERO;
        for (MonthSummaryResponse month : months) {
            takeHomePay = takeHomePay.add(month.takeHomePay());
            otherIncome = otherIncome.add(month.otherIncome());
            tithe = tithe.add(month.tithe());
            spending = spending.add(month.spending());
            saved = saved.add(month.saved());
        }
        BigDecimal availableIncome = takeHomePay.add(otherIncome).subtract(tithe);
        BigDecimal leftOver = availableIncome.subtract(spending).subtract(saved);
        BigDecimal savingsRate = takeHomePay.signum() > 0 ? saved.divide(takeHomePay, 4, RoundingMode.HALF_UP) : null;
        return new MonthSummaryResponse(takeHomePay, otherIncome, tithe, availableIncome, spending, saved, leftOver, savingsRate);
    }

    private BigDecimal add(BigDecimal total, BigDecimal amount) {
        return total == null ? amount : total.add(amount);
    }
}
