package com.service;

import com.dto.BankAccount;
import com.dto.IsaAllowance;
import com.dto.IsaKind;
import com.dto.Segment;
import com.dto.Transaction;
import com.dto.request.IsaAllowanceRequest;
import com.dto.response.IsaAccountPaidInResponse;
import com.dto.response.IsaAllowanceResponse;
import com.repository.AccountRepository;
import com.repository.IsaAllowanceRepository;
import com.repository.SegmentRepository;
import com.repository.TransactionRepository;
import com.repository.TransactionSpecifications;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

// The ISA allowance (rule 7): new money paid in during a tax year, 6 April to 5 April. An ISA is a
// Savings or Investments account with a kind of ISA. A move into an ISA counts because of the
// account it went to (MoveRules). Other money counts when it goes out
// of any account except an ISA in a segment marked as counting towards the ISA allowance, so money
// from savings or investments counts as new money. Transfers between ISAs
// leave an ISA, and growth comes into one, so neither counts; money taken back out doesn't give
// allowance back.
@Service
public class IsaService {

    private static final MonthDay TAX_YEAR_START = MonthDay.of(4, 6);
    private static final ZoneId UK = ZoneId.of("Europe/London");
    private static final BigDecimal MAXIMUM_ALLOWANCE = new BigDecimal("1000000");
    // Only offered as a suggestion when no earlier tax year has a Lifetime ISA limit saved.
    private static final BigDecimal FIRST_LIFETIME_LIMIT_SUGGESTION = new BigDecimal("4000.00");

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private IsaAllowanceRepository isaAllowanceRepository;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    public static int taxYearStarting(LocalDate date) {
        return MonthDay.from(date).isBefore(TAX_YEAR_START) ? date.getYear() - 1 : date.getYear();
    }

    @Transactional(readOnly = true)
    public IsaAllowanceResponse getAllowance(Integer startYear) {
        int year = startYear == null ? taxYearStarting(LocalDate.now(UK)) : startYear;
        checkYear(year);
        LocalDate start = TAX_YEAR_START.atYear(year);
        LocalDate end = TAX_YEAR_START.atYear(year + 1).minusDays(1);

        List<String> counting = segmentRepository.findAll().stream()
                .filter(Segment::isCountsTowardsIsa)
                .map(Segment::getName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        Set<String> countingKeys = counting.stream().map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());

        Map<Integer, BigDecimal> paidInByIsa = new LinkedHashMap<>();
        List<BankAccount> isas = accountRepository.findAll().stream()
                .filter(BankAccount::isIsa)
                .sorted(Comparator.comparing(BankAccount::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        isas.forEach(isa -> paidInByIsa.put(isa.getId(), BigDecimal.ZERO));

        // Moves count because of the account they went to; other money by its segment.
        BigDecimal paidIn = BigDecimal.ZERO;
        BigDecimal paidInWithoutAccount = BigDecimal.ZERO;
        for (Transaction transaction : transactionRepository.findAll(TransactionSpecifications.dateBetween(start, end))) {
            if (transaction.isMove()) {
                BigDecimal moved = MoveRules.isaPaidIn(transaction);
                if (moved.signum() > 0) {
                    BankAccount isa = transaction.getTransferAccount().isIsa() ? transaction.getTransferAccount() : transaction.getAccount();
                    paidInByIsa.merge(isa.getId(), moved, BigDecimal::add);
                    paidIn = paidIn.add(moved);
                }
                continue;
            }
            boolean counts = transaction.getSegment() != null
                    && countingKeys.contains(transaction.getSegment().toLowerCase(Locale.ROOT));
            if (!transaction.getAccount().isIsa() && counts && transaction.getAmount().signum() < 0) {
                paidIn = paidIn.subtract(transaction.getAmount());
                paidInWithoutAccount = paidInWithoutAccount.subtract(transaction.getAmount());
            }
        }

        List<IsaAccountPaidInResponse> isaAccounts = isas.stream()
                .map(isa -> new IsaAccountPaidInResponse(isa.getId(), isa.getName(), isa.getIsaKind(), paidInByIsa.get(isa.getId())))
                .toList();
        BigDecimal lifetimePaidIn = isaAccounts.stream()
                .filter(isa -> isa.isaKind() == IsaKind.LIFETIME)
                .map(IsaAccountPaidInResponse::paidIn)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        IsaAllowance saved = isaAllowanceRepository.findByStartYear(year).orElse(null);
        BigDecimal allowance = saved == null ? null : saved.getAmount();
        BigDecimal suggested = allowance != null ? null : isaAllowanceRepository
                .findFirstByStartYearLessThanOrderByStartYearDesc(year).map(IsaAllowance::getAmount).orElse(null);
        BigDecimal left = allowance == null ? null : allowance.subtract(paidIn);

        BigDecimal lifetimeLimit = saved == null ? null : saved.getLifetimeLimit();
        BigDecimal suggestedLifetimeLimit = lifetimeLimit != null ? null : isaAllowanceRepository.findAll().stream()
                .filter(earlier -> earlier.getStartYear() < year && earlier.getLifetimeLimit() != null)
                .max(Comparator.comparingInt(IsaAllowance::getStartYear))
                .map(IsaAllowance::getLifetimeLimit)
                .orElse(FIRST_LIFETIME_LIMIT_SUGGESTION);
        BigDecimal lifetimeLeft = lifetimeLimit == null ? null : lifetimeLimit.subtract(lifetimePaidIn);
        return new IsaAllowanceResponse(year, label(year), start, end, allowance, suggested, paidIn, left, counting,
                isaAccounts, paidInWithoutAccount, lifetimeLimit, suggestedLifetimeLimit, lifetimePaidIn, lifetimeLeft);
    }

    @Transactional
    public IsaAllowanceResponse setAllowance(int startYear, IsaAllowanceRequest request) {
        checkYear(startYear);
        if (request.amount() == null || request.amount().signum() < 0) {
            throw new IllegalArgumentException("The allowance must be £0 or more");
        }
        if (request.amount().compareTo(MAXIMUM_ALLOWANCE) > 0) {
            throw new IllegalArgumentException("That allowance is too large");
        }
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        IsaAllowance allowance = isaAllowanceRepository.findByStartYear(startYear)
                .orElseGet(() -> new IsaAllowance(startYear, amount));
        // A limit already saved is checked too, so lowering the allowance can't leave it above.
        BigDecimal lifetimeLimit = request.lifetimeLimit() != null
                ? request.lifetimeLimit().setScale(2, RoundingMode.HALF_UP)
                : allowance.getLifetimeLimit();
        if (lifetimeLimit != null && (lifetimeLimit.signum() < 0 || lifetimeLimit.compareTo(amount) > 0)) {
            throw new IllegalArgumentException("The Lifetime ISA limit must be between £0 and the allowance");
        }
        allowance.setAmount(amount);
        allowance.setLifetimeLimit(lifetimeLimit);
        isaAllowanceRepository.save(allowance);
        return getAllowance(startYear);
    }

    private void checkYear(int startYear) {
        if (startYear < 2000 || startYear > 2100) {
            throw new IllegalArgumentException("Choose a tax year between 2000 and 2100");
        }
    }

    private String label(int year) {
        return year + "/" + String.format("%02d", (year + 1) % 100);
    }
}
