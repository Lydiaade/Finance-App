package com.repository;

import com.dto.Transaction;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.Locale;

// FM-53: predicate builders for the account-scoped transactions query
// (AccountService.getPaginatedAccountTransactions), replacing the two hand-written native
// pagination queries introduced by FM-52. Each method returns a Specification<Transaction> that
// AccountService composes with Specification.where(...).and(...) - Spring Data derives both the
// row-fetching query and the count query from the same predicate, so there's no separate
// countQuery string to keep in sync (AC-1).
public class TransactionSpecifications {

    private static final String UNDEFINED_SEGMENT_NAME = "undefined";

    private TransactionSpecifications() {
    }

    // Always required - every call into this path is scoped to one bank account.
    public static Specification<Transaction> hasAccountId(int accountId) {
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("account").get("id"), accountId);
    }

    // The Transactions page: no account means every account.
    public static Specification<Transaction> forAccount(Integer accountId) {
        return accountId == null ? null : hasAccountId(accountId);
    }

    // Payee or memo containing the search text, ignoring case.
    public static Specification<Transaction> payeeOrMemoContains(String search) {
        if (!StringUtils.hasText(search)) {
            return null;
        }
        String pattern = "%" + search.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, criteriaBuilder) -> criteriaBuilder.or(
                criteriaBuilder.like(criteriaBuilder.lower(root.get("paid_to")), pattern, '\\'),
                criteriaBuilder.like(criteriaBuilder.lower(root.get("memo")), pattern, '\\'));
    }

    // true: only uncategorised transactions; false: only categorised ones; null: both.
    public static Specification<Transaction> uncategorised(Boolean uncategorised) {
        if (uncategorised == null) {
            return null;
        }
        return (root, query, criteriaBuilder) -> {
            // A move between your accounts has no segment but isn't waiting to be categorised.
            Predicate isUncategorised = criteriaBuilder.and(
                    criteriaBuilder.isNull(root.get("transferAccount")),
                    criteriaBuilder.or(
                            criteriaBuilder.isNull(root.get("segment")),
                            criteriaBuilder.equal(criteriaBuilder.lower(root.get("segment")), UNDEFINED_SEGMENT_NAME)));
            return uncategorised ? isUncategorised : criteriaBuilder.not(isUncategorised);
        };
    }

    // AC-3: both bounds inclusive. Callers are expected to pass either both dates or neither -
    // that "both or neither" validation lives in AccountService, not here.
    public static Specification<Transaction> dateBetween(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            return null;
        }
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.between(root.get("date"), startDate, endDate);
    }

    // AC-5/AC-6/AC-7/AC-12: exact, case-sensitive match, no trimming/normalization. A blank or
    // absent segment means "no filter" - callers should not add this predicate at all in that
    // case, which is why blank/null returns null here rather than an empty-string equality
    // predicate.
    public static Specification<Transaction> hasSegment(String segment) {
        if (!StringUtils.hasText(segment)) {
            return null;
        }
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("segment"), segment);
    }
}
