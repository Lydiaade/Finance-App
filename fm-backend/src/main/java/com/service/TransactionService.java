package com.service;

import com.dto.BankAccount;
import com.dto.PayeeSegmentRule;
import com.dto.PayeeTypeRule;
import com.dto.Segment;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.NewTransactionRequest;
import com.dto.request.UpdateTransactionSegmentRequest;
import com.dto.request.UpdateTransactionTypeRequest;
import com.dto.response.SegmentPreviewResponse;
import com.dto.response.TransactionResponse;
import com.dto.response.TransactionRowResponse;
import com.dto.response.UpdateTransactionSegmentResponse;
import com.dto.response.UpdateTransactionTypeResponse;
import com.helper.PayeeRuleMatcher;
import com.repository.AccountRepository;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.PayeeTypeRuleRepository;
import com.repository.TransactionRepository;
import com.repository.TransactionSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

@Service
public class TransactionService {
    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Autowired
    private PayeeTypeRuleRepository payeeTypeRuleRepository;

    @Autowired
    private SegmentService segmentService;

    @Autowired
    private TransferService transferService;

    private static final int MAXIMUM_PAGE_SIZE = 100;

    // The Transactions page: every account unless one is chosen, newest first. Each filter is
    // optional; uncategorised true/false keeps only uncategorised or only categorised transactions.
    @Transactional(readOnly = true)
    public Page<TransactionRowResponse> searchTransactions(int page, int size, String search, YearMonth month,
                                                           Integer accountId, String segment, Boolean uncategorised) {
        if (page < 0 || size < 1 || size > MAXIMUM_PAGE_SIZE) {
            throw new IllegalArgumentException("Page must be 0 or more and size between 1 and " + MAXIMUM_PAGE_SIZE);
        }
        Specification<Transaction> specification = Specification
                .where(TransactionSpecifications.forAccount(accountId))
                .and(month == null ? null : TransactionSpecifications.dateBetween(month.atDay(1), month.atEndOfMonth()))
                .and(TransactionSpecifications.hasSegment(segment))
                .and(TransactionSpecifications.uncategorised(uncategorised))
                .and(TransactionSpecifications.payeeOrMemoContains(search));
        Sort newestFirst = Sort.by(Sort.Order.desc("date"), Sort.Order.desc("id"));
        return transactionRepository.findAll(specification, PageRequest.of(page, size, newestFirst))
                .map(TransactionRowResponse::from);
    }

    public List<Transaction> getAllTransactions() {
        return transactionRepository.findAll();
    }

    // FM-23: manual "add transaction" entry point. Validation lives here (not the controller)
    // per CLAUDE.md layering - the frontend also validates, but there is no auth, so anything
    // hitting this endpoint directly must still be checked server-side.
    // @Transactional: when request.segment() names a brand-new segment, getOrCreateSegment(...)
    // below performs its own write (a new Segment row) before the transaction itself is saved -
    // two independent writes, same reasoning as updateTransactionSegment above, just lower blast
    // radius (a stray unused Segment row rather than a missed rule/bulk-rename).
    @Transactional
    public TransactionResponse addManualTransaction(NewTransactionRequest request) {
        if (request.amount() == null) {
            throw new IllegalArgumentException("Amount is required");
        }
        if (request.amount().compareTo(BigDecimal.ZERO) == 0) {
            throw new IllegalArgumentException("Amount cannot be zero");
        }
        if (request.paid_to() == null || request.paid_to().isBlank()) {
            throw new IllegalArgumentException("Paid to is required");
        }
        if (request.date() == null) {
            throw new IllegalArgumentException("Date is required");
        }
        if (request.date().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Date cannot be in the future");
        }

        if (request.accountId() == null) {
            throw new IllegalArgumentException("Account is required");
        }
        BankAccount account = accountRepository.findById(request.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Account does not exist"));

        // fileUpload intentionally left null - this transaction was not created via CSV import.
        // category is left null (not populated from the request) - it is a bank-provided
        // transaction-type descriptor (e.g. "Debit"/"Bill Payment") assigned only by CSVHelper on
        // CSV import, and is conceptually unrelated to the user-facing segment dropdown.
        Transaction transaction = new Transaction(
                request.date(), account, request.amount(), null, request.paid_to(), request.memo());
        if (request.segment() != null && !request.segment().isBlank()) {
            // FM-19 AC-10/AC-11/AC-12: an explicit, deliberate in-form segment choice always wins
            // over any payee rule, and going through getOrCreateSegment guarantees the same
            // case-insensitive dedup as the inline-edit path if the typed name is brand new.
            Segment segment = segmentService.getOrCreateSegment(request.segment());
            transaction.setSegment(segment.getName());
        } else {
            // FM-19 AC-10: no explicit segment supplied - fall back to a payee rule (exact, or a
            // "contains" rule) if one exists, instead of leaving the entity's "Undefined" default.
            PayeeRuleMatcher.findSegmentRule(payeeSegmentRuleRepository, request.paid_to()).ifPresent(rule -> {
                transaction.setSegment(rule.getSegment());
                if (rule.getTransferAccount() != null && rule.getTransferAccount().getId() != account.getId()) {
                    transaction.setTransferAccount(rule.getTransferAccount());
                }
            });
        }
        // else (no explicit segment, no matching rule): leave the entity's "Undefined" default in
        // place rather than overwriting it with null.
        // An explicit type wins; otherwise the segment's role, then the payee's type rule. A move to
        // one of your accounts (from a payee rule) is a transfer and is linked to its other side.
        if (transaction.isMove() && (request.type() == null || request.type() == TransactionType.TRANSFER)) {
            transaction.setType(TransactionType.TRANSFER);
            Transaction move = transactionRepository.save(transaction);
            transferService.connect(move);
            return TransactionResponse.from(move);
        }
        transaction.setTransferAccount(null);
        if (request.type() != null) {
            transaction.setType(request.type());
        } else {
            SegmentTypeRule.apply(transaction, null, segmentService.findByName(transaction.getSegment()).orElse(null));
            payeeTypeRuleRepository.findByPaidTo(request.paid_to())
                    .ifPresent(rule -> transaction.setType(rule.getType()));
        }
        Transaction saved = transactionRepository.save(transaction);
        return TransactionResponse.from(saved);
    }

    @Transactional
    public void deleteTransaction(int id){
        transactionRepository.findById(id).ifPresent(transaction -> {
            transferService.beforeDeleting(List.of(transaction));
            transactionRepository.delete(transaction);
        });
    }

    // FM-19 AC-4: read-only preview - counts OTHER transactions system-wide (all bank accounts)
    // sharing this transaction's exact paid_to, excluding the transaction being edited itself.
    // Deliberately has zero side effects: no rule is created/touched, no transaction is touched.
    public SegmentPreviewResponse previewSegmentChange(int transactionId) throws FileNotFoundException {
        Transaction transaction = getTransactionOrThrow(transactionId);
        long count = transactionRepository.countByPaidToExcludingId(transaction.getPaid_to(), transactionId);
        return new SegmentPreviewResponse((int) count);
    }

    // Commits the segment edit, in this order:
    //   1. the transaction's own segment is updated, and its type follows (SegmentTypeRule)
    //   2. the paid_to -> segment rule is created/updated, unless rememberForPayee is false
    //      ("Always use this for [payee]" unticked)
    //   3. only if applyToExisting is true, the payee's other transactions are updated too
    // @Transactional: these writes commit or roll back together.
    @Transactional
    public UpdateTransactionSegmentResponse updateTransactionSegment(int transactionId, UpdateTransactionSegmentRequest request) throws FileNotFoundException {
        if (request.segment() == null || request.segment().isBlank()) {
            throw new IllegalArgumentException("Segment is required");
        }
        Transaction transaction = getTransactionOrThrow(transactionId);

        // AC-11/AC-12: case-insensitive dedup on segment creation, scoped to this new path only.
        Segment canonicalSegment = segmentService.getOrCreateSegment(request.segment());
        String segmentName = canonicalSegment.getName();
        String paidTo = transaction.getPaid_to();

        // 1. own transaction's segment, with its type following the segment's role. Choosing a
        // segment for a move between your accounts makes it an ordinary transaction again.
        if (transaction.isMove()) {
            transferService.clearMove(transaction);
        }
        applyTypeRules(transaction, canonicalSegment);
        transaction.setSegment(segmentName);
        transaction = transactionRepository.save(transaction);

        // 2. paid_to -> segment rule, unless the user chose not to remember it for this payee.
        // Without a payee there's nothing to remember.
        if (request.remembersPayee() && paidTo != null && !paidTo.isBlank()) {
            PayeeSegmentRule rule = payeeSegmentRuleRepository.findByPaidTo(paidTo)
                    .orElseGet(() -> new PayeeSegmentRule(paidTo, segmentName));
            rule.setSegment(segmentName);
            payeeSegmentRuleRepository.save(rule);
        }

        // 3. the payee's other transactions: all of them if applyToExisting is true, or just the
        // uncategorised ones when the payee is remembered, so earlier choices are never overwritten.
        int updatedCount = 0;
        List<Transaction> others = List.of();
        if (request.applyToExisting()) {
            others = transactionRepository.findAllByPaidToExcludingId(paidTo, transactionId);
        } else if (request.remembersPayee() && paidTo != null && !paidTo.isBlank()) {
            others = transactionRepository.findUncategorisedByPaidToExcludingId(paidTo, transactionId);
        }
        if (!others.isEmpty()) {
            for (Transaction other : others) {
                if (other.isMove()) {
                    transferService.clearMove(other);
                }
                applyTypeRules(other, canonicalSegment);
                other.setSegment(segmentName);
            }
            transactionRepository.saveAll(others);
            updatedCount = others.size();
        }

        return new UpdateTransactionSegmentResponse(TransactionResponse.from(transaction), updatedCount);
    }

    // The same order as adding and importing: the segment's role, then the payee's type rule.
    private void applyTypeRules(Transaction transaction, Segment next) {
        SegmentTypeRule.apply(transaction, segmentService.findByName(transaction.getSegment()).orElse(null), next);
        payeeTypeRuleRepository.findByPaidTo(transaction.getPaid_to())
                .ifPresent(rule -> transaction.setType(rule.getType()));
    }

    public SegmentPreviewResponse previewTypeChange(int transactionId) throws FileNotFoundException {
        return previewSegmentChange(transactionId);
    }

    @Transactional
    public UpdateTransactionTypeResponse updateTransactionType(int transactionId, UpdateTransactionTypeRequest request) throws FileNotFoundException {
        if (request.type() == null) {
            throw new IllegalArgumentException("Type is required");
        }
        Transaction transaction = getTransactionOrThrow(transactionId);
        String paidTo = transaction.getPaid_to();

        // Calling a move spending or income means it isn't a move between your accounts.
        if (transaction.isMove() && request.type() != TransactionType.TRANSFER) {
            transferService.clearMove(transaction);
        }
        transaction.setType(request.type());
        transaction = transactionRepository.save(transaction);

        // Without a payee there's nothing to remember, and "the same payee" would mean every
        // other transaction with no payee.
        if (paidTo == null || paidTo.isBlank()) {
            return new UpdateTransactionTypeResponse(TransactionResponse.from(transaction), 0);
        }

        PayeeTypeRule rule = payeeTypeRuleRepository.findByPaidTo(paidTo)
                .orElseGet(() -> new PayeeTypeRule(paidTo, request.type()));
        rule.setType(request.type());
        payeeTypeRuleRepository.save(rule);

        int updatedCount = 0;
        if (request.applyToExisting()) {
            List<Transaction> others = transactionRepository.findAllByPaidToExcludingId(paidTo, transactionId);
            for (Transaction other : others) {
                other.setType(request.type());
            }
            transactionRepository.saveAll(others);
            updatedCount = others.size();
        }

        return new UpdateTransactionTypeResponse(TransactionResponse.from(transaction), updatedCount);
    }

    private Transaction getTransactionOrThrow(int transactionId) throws FileNotFoundException {
        Optional<Transaction> transaction = transactionRepository.findById(transactionId);
        if (transaction.isEmpty()) {
            throw new FileNotFoundException("This transaction does not exist");
        }
        return transaction.get();
    }
}
