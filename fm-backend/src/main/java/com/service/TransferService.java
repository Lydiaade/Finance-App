package com.service;

import com.dto.BankAccount;
import com.dto.DismissedTransferPair;
import com.dto.PayeeSegmentRule;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.NewMoveRequest;
import com.dto.request.SetTransferAccountRequest;
import com.dto.request.TransferPairRequest;
import com.dto.response.TransactionRowResponse;
import com.dto.response.TransferSuggestionResponse;
import com.repository.AccountRepository;
import com.repository.DismissedTransferPairRepository;
import com.repository.FileUploadRepository;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

// Money moved between your own accounts. Each side of a move knows the other account, and the two
// sides are linked once both are known. An account that has never had a file imported gets its
// side added by the app; otherwise its side links when its file brings it in.
@Service
public class TransferService {

    private static final String UNDEFINED_SEGMENT_NAME = "Undefined";
    private static final int MATCH_DAYS = 3;
    // Two sides each marked as a move to the other's account: banks can take longer than 3 days.
    private static final int MARKED_MATCH_DAYS = 10;
    private static final int MAXIMUM_SUGGESTIONS = 20;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private FileUploadRepository fileUploadRepository;

    @Autowired
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Autowired
    private DismissedTransferPairRepository dismissedTransferPairRepository;

    // "Moved between my accounts": money out of one account and into the other. A side a bank
    // file has already brought in is used instead of adding it again.
    @Transactional
    public TransactionRowResponse createMove(NewMoveRequest request) throws FileNotFoundException {
        if (request.fromAccountId() == null || request.toAccountId() == null) {
            throw new IllegalArgumentException("Choose the accounts the money moved from and to");
        }
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new IllegalArgumentException("Choose two different accounts");
        }
        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new IllegalArgumentException("Enter an amount more than £0");
        }
        if (request.date() == null) {
            throw new IllegalArgumentException("Choose the date");
        }
        if (request.date().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("The date can't be in the future");
        }
        BankAccount from = account(request.fromAccountId());
        BankAccount to = account(request.toAccountId());
        BigDecimal amount = request.amount();

        Transaction out = findSide(from, amount.negate(), request.date(), to)
                .orElseGet(() -> newSide(from, amount.negate(), request.date(), to, false));
        Transaction in = findSide(to, amount, request.date(), from)
                .orElseGet(() -> newSide(to, amount, request.date(), from, false));
        out.setMoveChosen(true);
        in.setMoveChosen(true);
        link(out, in);
        return TransactionRowResponse.from(out);
    }

    // Choosing "Moved to" or "Moved from" an account for one transaction.
    @Transactional
    public TransactionRowResponse setTransferAccount(int transactionId, SetTransferAccountRequest request) throws FileNotFoundException {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new FileNotFoundException("This transaction does not exist"));
        if (request.accountId() == null) {
            clearMove(transaction);
            return TransactionRowResponse.from(transactionRepository.save(transaction));
        }
        BankAccount other = account(request.accountId());
        if (other.getId() == transaction.getAccount().getId()) {
            throw new IllegalArgumentException("Choose a different account from the one it's in");
        }
        moveTo(transaction, other);
        transaction.setMoveChosen(true);
        transactionRepository.save(transaction);
        if (request.remembersPayee() && transaction.getPaid_to() != null && !transaction.getPaid_to().isBlank()) {
            PayeeSegmentRule rule = payeeSegmentRuleRepository.findByPaidTo(transaction.getPaid_to())
                    .orElseGet(() -> new PayeeSegmentRule(transaction.getPaid_to(), UNDEFINED_SEGMENT_NAME));
            rule.setSegment(UNDEFINED_SEGMENT_NAME);
            rule.setTransferAccount(other);
            payeeSegmentRuleRepository.save(rule);
            // The rule shows the payee's other payments are moves too, so any with a clear match link
            // now. This one stays with the account just chosen.
            linkClear(unlinkedTransactions().stream().filter(unlinked -> unlinked.getId() != transactionId).toList());
        }
        return TransactionRowResponse.from(transaction);
    }

    // Makes a transaction a move to (or from) another account and finds or adds its other side.
    public void moveTo(Transaction transaction, BankAccount other) {
        boolean alreadyThere = transaction.getTransferAccount() != null
                && transaction.getTransferAccount().getId() == other.getId();
        if (alreadyThere) {
            return;
        }
        detach(transaction);
        makeMove(transaction, other);
        transactionRepository.save(transaction);
        connect(transaction);
    }

    // Pairs that look like the same move (see MoveMatcher), closest dates first.
    @Transactional(readOnly = true)
    public List<TransferSuggestionResponse> getSuggestions() {
        return moveMatcher().possiblePairs(unlinkedTransactions()).stream()
                .limit(MAXIMUM_SUGGESTIONS)
                .map(pair -> new TransferSuggestionResponse(TransactionRowResponse.from(pair.out()), TransactionRowResponse.from(pair.in())))
                .toList();
    }

    // Links every pair that's clearly the same move, across all accounts and dates, and returns how
    // many. Pairs that aren't clear are left as suggestions.
    @Transactional
    public int linkClearMoves() {
        return linkClear(unlinkedTransactions());
    }

    private int linkClear(List<Transaction> transactions) {
        List<MoveMatcher.Pair> pairs = moveMatcher().clearPairs(transactions);
        for (MoveMatcher.Pair pair : pairs) {
            replaceGuessAndLink(pair.out(), pair.in());
        }
        return pairs.size();
    }

    private MoveMatcher moveMatcher() {
        Set<String> dismissed = new HashSet<>();
        for (DismissedTransferPair pair : dismissedTransferPairRepository.findAll()) {
            dismissed.add(pair.getOutTransactionId() + ":" + pair.getInTransactionId());
        }
        return new MoveMatcher(payeeSegmentRuleRepository.findAll(),
                pair -> dismissed.contains(pair.out().getId() + ":" + pair.in().getId()));
    }

    // Includes transactions whose other side was only added by the app, which a real one can replace.
    private List<Transaction> unlinkedTransactions() {
        List<Transaction> transactions = new ArrayList<>(transactionRepository.findAllByLinkedTransactionIsNull());
        transactions.addAll(transactionRepository.findAllByLinkedTransaction_AddedByAppTrue());
        return transactions;
    }

    // Unlinking first removes a side the app added in the account a payee rule guessed.
    private void replaceGuessAndLink(Transaction out, Transaction in) {
        detach(out);
        detach(in);
        link(out, in);
    }

    @Transactional
    public TransactionRowResponse linkPair(TransferPairRequest request) throws FileNotFoundException {
        Transaction out = transaction(request.outTransactionId());
        Transaction in = transaction(request.inTransactionId());
        if (out.getAccount().getId() == in.getAccount().getId()) {
            throw new IllegalArgumentException("Both sides are in the same account");
        }
        if (out.getAmount().signum() >= 0 || out.getAmount().negate().compareTo(in.getAmount()) != 0) {
            throw new IllegalArgumentException("A move needs money out of one account and the same amount into the other");
        }
        if (!moveMatcher().couldBeTheSameMove(out, in)) {
            throw new IllegalArgumentException("One of these is already part of another move between your accounts");
        }
        replaceGuessAndLink(out, in);
        return TransactionRowResponse.from(out);
    }

    @Transactional
    public void dismissPair(TransferPairRequest request) throws FileNotFoundException {
        Transaction out = transaction(request.outTransactionId());
        Transaction in = transaction(request.inTransactionId());
        if (!dismissedTransferPairRepository.existsByOutTransactionIdAndInTransactionId(out.getId(), in.getId())) {
            dismissedTransferPairRepository.save(new DismissedTransferPair(out.getId(), in.getId()));
        }
    }

    // Bank file rows that are moves already typed in or added by the app on this account: the same
    // amount within 3 days. Each move goes to its nearest row in the file, so another payment of
    // the same amount a day earlier isn't mistaken for it. Returns the rows matched.
    public Set<Transaction> claimKnownSides(BankAccount account, List<Transaction> rows) {
        Set<Transaction> claimedRows = Collections.newSetFromMap(new IdentityHashMap<>());
        if (rows.isEmpty()) {
            return claimedRows;
        }
        LocalDate earliest = rows.stream().map(Transaction::getDate).min(LocalDate::compareTo).orElseThrow();
        LocalDate latest = rows.stream().map(Transaction::getDate).max(LocalDate::compareTo).orElseThrow();
        List<Transaction> known = transactionRepository.findAllByAccount_IdAndTransferAccountIsNotNullAndFileUploadIsNullAndDateBetween(
                account.getId(), earliest.minusDays(MATCH_DAYS), latest.plusDays(MATCH_DAYS));
        List<Transaction[]> candidates = new ArrayList<>();
        for (Transaction side : known) {
            for (Transaction row : rows) {
                if (side.getAmount().compareTo(row.getAmount()) == 0 && daysBetween(side.getDate(), row.getDate()) <= MATCH_DAYS) {
                    candidates.add(new Transaction[]{side, row});
                }
            }
        }
        candidates.sort(Comparator.comparingLong(pair -> daysBetween(pair[0].getDate(), pair[1].getDate())));
        Set<Integer> claimedSides = new HashSet<>();
        for (Transaction[] pair : candidates) {
            Transaction side = pair[0];
            Transaction row = pair[1];
            if (claimedSides.contains(side.getId()) || claimedRows.contains(row)) {
                continue;
            }
            claimedSides.add(side.getId());
            claimedRows.add(row);
            if (side.isAddedByApp()) {
                side.setAddedByApp(false);
                transactionRepository.save(side);
            }
        }
        return claimedRows;
    }

    // After an import: rows a payee rule made into moves find or get their other side, and rows
    // that are the missing side of a move you've already said happened are linked to it.
    @Transactional
    public void connectImported(List<Transaction> imported) {
        for (Transaction transaction : imported) {
            if (transaction.isMove()) {
                if (transaction.getLinkedTransaction() == null) {
                    connect(transaction);
                }
                continue;
            }
            transactionRepository
                    .findAllByTransferAccount_IdAndLinkedTransactionIsNullAndDateBetween(transaction.getAccount().getId(),
                            transaction.getDate().minusDays(MATCH_DAYS), transaction.getDate().plusDays(MATCH_DAYS))
                    .stream()
                    .filter(side -> side.getAmount().negate().compareTo(transaction.getAmount()) == 0)
                    .min(Comparator.comparingLong(side -> daysBetween(side.getDate(), transaction.getDate())))
                    .ifPresent(side -> link(side, transaction));
        }
    }

    // Finds the other side of a move in the other account, or adds it when that account has never
    // had a file imported. Otherwise it waits for that account's file.
    public void connect(Transaction move) {
        BankAccount other = move.getTransferAccount();
        Optional<Transaction> side = findSide(other, move.getAmount().negate(), move.getDate(), move.getAccount())
                .filter(found -> found.getId() != move.getId());
        if (side.isEmpty()) {
            side = transactionRepository.findAllByTransferAccount_IdAndLinkedTransactionIsNullAndDateBetween(move.getAccount().getId(),
                            move.getDate().minusDays(MARKED_MATCH_DAYS), move.getDate().plusDays(MARKED_MATCH_DAYS))
                    .stream()
                    .filter(found -> found.getAccount().getId() == other.getId() && found.getId() != move.getId())
                    .filter(found -> found.getAmount().negate().compareTo(move.getAmount()) == 0)
                    .min(Comparator.comparingLong(found -> daysBetween(found.getDate(), move.getDate())));
        }
        if (side.isPresent()) {
            link(move, side.get());
        } else if (!fileUploadRepository.existsByBankAccount_Id(other.getId())) {
            link(move, newSide(other, move.getAmount().negate(), move.getDate(), move.getAccount(), true));
        }
    }

    // Turns a move back into an ordinary transaction (e.g. a segment was chosen for it).
    // Undoing a link between two real transactions is remembered, so matching won't link them again.
    public void clearMove(Transaction transaction) {
        Transaction other = transaction.getLinkedTransaction();
        if (other != null && !other.isAddedByApp()) {
            Transaction out = transaction.getAmount().signum() < 0 ? transaction : other;
            Transaction in = out == transaction ? other : transaction;
            if (!dismissedTransferPairRepository.existsByOutTransactionIdAndInTransactionId(out.getId(), in.getId())) {
                dismissedTransferPairRepository.save(new DismissedTransferPair(out.getId(), in.getId()));
            }
        }
        transaction.setMoveChosen(false);
        detach(transaction);
        transaction.setTransferAccount(null);
        transaction.setType(null);
        transaction.setAddedByApp(false);
    }

    // Before transactions are deleted (an import undone, one deleted): the other sides are
    // unlinked. A side the app added goes; one from a file goes back to an ordinary transaction;
    // one typed in keeps its account, waiting for the file to bring the side in again.
    public void beforeDeleting(Collection<Transaction> deleting) {
        Set<Integer> ids = new HashSet<>();
        deleting.forEach(transaction -> ids.add(transaction.getId()));
        for (Transaction transaction : deleting) {
            Transaction other = transaction.getLinkedTransaction();
            transaction.setLinkedTransaction(null);
            if (other != null && !ids.contains(other.getId())) {
                release(other);
            }
        }
        transactionRepository.saveAll(deleting);
        transactionRepository.flush();
    }

    // Before an account is deleted: moves into it from other accounts become ordinary transactions,
    // and payee rules moving money into it are removed.
    public void beforeDeletingAccount(int accountId) {
        beforeDeleting(transactionRepository.findAllByAccount_Id(accountId));
        for (Transaction transaction : transactionRepository.findAllByTransferAccount_Id(accountId)) {
            if (transaction.getAccount().getId() != accountId) {
                transaction.setLinkedTransaction(null);
                transaction.setTransferAccount(null);
                transaction.setType(null);
                transaction.setMoveChosen(false);
                transactionRepository.save(transaction);
            }
        }
        payeeSegmentRuleRepository.deleteAll(payeeSegmentRuleRepository.findAll().stream()
                .filter(rule -> rule.getTransferAccount() != null && rule.getTransferAccount().getId() == accountId)
                .toList());
        transactionRepository.flush();
    }

    private void detach(Transaction transaction) {
        Transaction other = transaction.getLinkedTransaction();
        if (other == null) {
            return;
        }
        transaction.setLinkedTransaction(null);
        release(other);
    }

    private void release(Transaction side) {
        side.setLinkedTransaction(null);
        if (side.isAddedByApp()) {
            transactionRepository.save(side);
            transactionRepository.flush();
            transactionRepository.delete(side);
            return;
        }
        if (side.getFileUpload() != null) {
            side.setTransferAccount(null);
            side.setType(null);
            side.setMoveChosen(false);
        }
        transactionRepository.save(side);
    }

    private void link(Transaction a, Transaction b) {
        makeMove(a, b.getAccount());
        makeMove(b, a.getAccount());
        a.setLinkedTransaction(b);
        b.setLinkedTransaction(a);
        transactionRepository.save(a);
        transactionRepository.save(b);
    }

    // A move has no segment; how it counts comes from the two accounts.
    private void makeMove(Transaction transaction, BankAccount other) {
        transaction.setTransferAccount(other);
        transaction.setType(TransactionType.TRANSFER);
        transaction.setSegment(UNDEFINED_SEGMENT_NAME);
    }

    // An existing transaction in this account that could be the other side: the same amount
    // within 3 days, not linked, and not a move to some other account.
    private Optional<Transaction> findSide(BankAccount account, BigDecimal amount, LocalDate date, BankAccount other) {
        return transactionRepository.findAllByAccount_IdAndDateBetweenAndLinkedTransactionIsNull(
                        account.getId(), date.minusDays(MATCH_DAYS), date.plusDays(MATCH_DAYS))
                .stream()
                .filter(candidate -> candidate.getAmount().compareTo(amount) == 0)
                .filter(candidate -> candidate.getTransferAccount() == null || candidate.getTransferAccount().getId() == other.getId())
                .min(Comparator.comparingLong(candidate -> daysBetween(candidate.getDate(), date)));
    }

    private Transaction newSide(BankAccount account, BigDecimal amount, LocalDate date, BankAccount other, boolean addedByApp) {
        Transaction side = new Transaction(date, account, amount, "Transfer", other.getName(), "");
        makeMove(side, other);
        side.setAddedByApp(addedByApp);
        return transactionRepository.save(side);
    }

    private BankAccount account(int id) throws FileNotFoundException {
        return accountRepository.findById(id).orElseThrow(() -> new FileNotFoundException("This account does not exist"));
    }

    private Transaction transaction(Integer id) throws FileNotFoundException {
        if (id == null) {
            throw new IllegalArgumentException("Choose both transactions");
        }
        return transactionRepository.findById(id).orElseThrow(() -> new FileNotFoundException("This transaction does not exist"));
    }

    private long daysBetween(LocalDate a, LocalDate b) {
        return Math.abs(ChronoUnit.DAYS.between(a, b));
    }
}
