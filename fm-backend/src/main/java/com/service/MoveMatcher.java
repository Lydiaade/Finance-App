package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.PayeeSegmentRule;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.helper.PayeeRuleMatcher;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

// Works out which transactions are two sides of the same move between your accounts: the same
// amount out of one and into another, a few days apart. A payee rule can only name one account, so
// for a payee like "AMERICAN EXPRESS" with two cards its account is a guess, and a match overrides it.
public class MoveMatcher {

    private static final String UNDEFINED_SEGMENT_NAME = "Undefined";
    private static final int MATCH_DAYS = 3;
    // Card payments can take longer to show on the card, over a weekend for example.
    private static final int CARD_MATCH_DAYS = 5;
    // Two sides each marked as a move to the other's account.
    private static final int MARKED_MATCH_DAYS = 10;

    public record Pair(Transaction out, Transaction in) {
        long days() {
            return Math.abs(ChronoUnit.DAYS.between(out.getDate(), in.getDate()));
        }
    }

    private static final Comparator<Pair> CLOSEST_THEN_NEWEST = Comparator.comparingLong(Pair::days)
            .thenComparing(pair -> pair.out().getDate(), Comparator.reverseOrder())
            .thenComparing(pair -> pair.out().getId())
            .thenComparing(pair -> pair.in().getId());

    private final List<PayeeSegmentRule> moveRules;
    private final List<PayeeSegmentRule> rules;
    private final Predicate<Pair> dismissed;

    public MoveMatcher(List<PayeeSegmentRule> rules, Predicate<Pair> dismissed) {
        this.rules = rules;
        this.moveRules = rules.stream().filter(rule -> rule.getTransferAccount() != null).toList();
        this.dismissed = dismissed;
    }

    // Every pair that could be a move, closest dates first, each transaction in one pair at most.
    public List<Pair> possiblePairs(Collection<Transaction> transactions) {
        return eachOnce(candidates(transactions));
    }

    // Pairs clear enough to link without asking: something besides the date and amount says it's a
    // move, neither side has been given a segment, and only one account fits. When a rule or your
    // own choice names an account that fits, that one is used.
    public List<Pair> clearPairs(Collection<Transaction> transactions) {
        List<Pair> remaining = new ArrayList<>(candidates(transactions).stream()
                .filter(pair -> isUncategorised(pair.out()) && isUncategorised(pair.in()))
                .filter(this::looksLikeAMove)
                .toList());
        List<Pair> clear = new ArrayList<>();
        // Linking one pair can make another clear, so this repeats until nothing changes.
        while (true) {
            List<Pair> found = eachOnce(clearNow(remaining));
            if (found.isEmpty()) {
                return clear;
            }
            clear.addAll(found);
            Set<Integer> used = new HashSet<>();
            found.forEach(pair -> {
                used.add(pair.out().getId());
                used.add(pair.in().getId());
            });
            remaining.removeIf(pair -> used.contains(pair.out().getId()) || used.contains(pair.in().getId()));
        }
    }

    // Money out of one account and the same amount into another, where neither side is already a
    // move to some other account, unless a payee rule only guessed that account.
    public boolean couldBeTheSameMove(Transaction out, Transaction in) {
        if (out.getAccount().getId() == in.getAccount().getId() || !isFree(out) || !isFree(in)) {
            return false;
        }
        boolean outElsewhere = out.isMove() && !pointsTo(out, in.getAccount());
        boolean inElsewhere = in.isMove() && !pointsTo(in, out.getAccount());
        if (!outElsewhere && !inElsewhere) {
            return true;
        }
        return (!outElsewhere || isRuleGuess(out)) && (!inElsewhere || isRuleGuess(in))
                && looksLikeAMove(new Pair(out, in));
    }

    // Not linked, or linked only to a side the app added because of a payee rule's guess.
    public boolean isFree(Transaction transaction) {
        return transaction.getLinkedTransaction() == null
                || (transaction.getLinkedTransaction().isAddedByApp() && isRuleGuess(transaction));
    }

    private List<Pair> candidates(Collection<Transaction> transactions) {
        Map<BigDecimal, List<Transaction>> moneyIn = new HashMap<>();
        List<Transaction> moneyOut = new ArrayList<>();
        for (Transaction transaction : transactions) {
            if (transaction.getAmount().signum() > 0) {
                moneyIn.computeIfAbsent(transaction.getAmount().stripTrailingZeros(), amount -> new ArrayList<>()).add(transaction);
            } else if (transaction.getAmount().signum() < 0) {
                moneyOut.add(transaction);
            }
        }
        List<Pair> pairs = new ArrayList<>();
        for (Transaction out : moneyOut) {
            for (Transaction in : moneyIn.getOrDefault(out.getAmount().negate().stripTrailingZeros(), List.of())) {
                Pair pair = new Pair(out, in);
                if (pair.days() <= windowFor(pair) && couldBeTheSameMove(out, in) && !dismissed.test(pair)) {
                    pairs.add(pair);
                }
            }
        }
        return pairs;
    }

    private List<Pair> clearNow(List<Pair> pairs) {
        Map<Integer, List<Pair>> byTransaction = new HashMap<>();
        for (Pair pair : pairs) {
            byTransaction.computeIfAbsent(pair.out().getId(), id -> new ArrayList<>()).add(pair);
            byTransaction.computeIfAbsent(pair.in().getId(), id -> new ArrayList<>()).add(pair);
        }
        return pairs.stream()
                .filter(pair -> isOnlyChoice(pair, byTransaction.get(pair.out().getId()), true)
                        && isOnlyChoice(pair, byTransaction.get(pair.in().getId()), false))
                .toList();
    }

    // A transaction's choices are judged by what the other side shows: a card's "payment received"
    // says which card, but not which payment out of the everyday account it was. Several matches
    // in one account are fine when each shows it's a move, and the nearest is linked.
    private boolean isOnlyChoice(Pair pair, List<Pair> choices, boolean forOut) {
        boolean anyMarked = choices.stream().anyMatch(this::isMarked);
        if (anyMarked && !isMarked(pair)) {
            return false;
        }
        List<Pair> fitting = choices.stream().filter(choice -> !anyMarked || isMarked(choice)).toList();
        Predicate<Pair> otherSideShows = forOut ? this::inShowsAMove : this::outShowsAMove;
        if (fitting.stream().anyMatch(otherSideShows)) {
            if (!otherSideShows.test(pair)) {
                return false;
            }
            fitting = fitting.stream().filter(otherSideShows).toList();
        } else if (fitting.size() > 1) {
            return false;
        }
        return fitting.stream()
                .map(choice -> (forOut ? choice.in() : choice.out()).getAccount().getId())
                .distinct().count() == 1;
    }

    private List<Pair> eachOnce(List<Pair> pairs) {
        Set<Integer> used = new HashSet<>();
        List<Pair> chosen = new ArrayList<>();
        for (Pair pair : pairs.stream().sorted(CLOSEST_THEN_NEWEST).toList()) {
            if (!used.contains(pair.out().getId()) && !used.contains(pair.in().getId())) {
                used.add(pair.out().getId());
                used.add(pair.in().getId());
                chosen.add(pair);
            }
        }
        return chosen;
    }

    private int windowFor(Pair pair) {
        if (pointsTo(pair.out(), pair.in().getAccount()) && pointsTo(pair.in(), pair.out().getAccount())) {
            return MARKED_MATCH_DAYS;
        }
        return pair.in().getAccount().getAccountType() == BankAccountType.CREDIT_CARD ? CARD_MATCH_DAYS : MATCH_DAYS;
    }

    // Date and amount alone aren't enough: a £20 card refund can match an unrelated £20 purchase.
    private boolean looksLikeAMove(Pair pair) {
        return outShowsAMove(pair) || inShowsAMove(pair);
    }

    private boolean outShowsAMove(Pair pair) {
        Transaction out = pair.out();
        Transaction in = pair.in();
        return isMarked(pair) || ruleSuggests(out, in.getAccount()) || namesBank(out, in.getAccount())
                || (!out.isMove() && out.getType() == TransactionType.TRANSFER && MoveRules.holdsSavings(in.getAccount().getAccountType()));
    }

    private boolean inShowsAMove(Pair pair) {
        Transaction out = pair.out();
        Transaction in = pair.in();
        return isMarked(pair) || ruleSuggests(in, out.getAccount()) || namesBank(in, out.getAccount()) || isCardPaymentReceived(in);
    }

    private boolean isMarked(Pair pair) {
        return pointsTo(pair.out(), pair.in().getAccount()) || pointsTo(pair.in(), pair.out().getAccount());
    }

    private boolean pointsTo(Transaction side, BankAccount account) {
        return side.getTransferAccount() != null && side.getTransferAccount().getId() == account.getId();
    }

    // The payee has a move rule for this account, or for another account of the same type.
    private boolean ruleSuggests(Transaction side, BankAccount other) {
        BankAccount named = moveRuleAccount(side);
        return named != null && (named.getId() == other.getId()
                || (named.getAccountType() != null && named.getAccountType() == other.getAccountType()));
    }

    // An account you chose yourself is never a guess, even when you also remembered it for the payee.
    private boolean isRuleGuess(Transaction side) {
        BankAccount named = side.isMove() && !side.isMoveChosen() ? moveRuleAccount(side) : null;
        return named != null && pointsTo(side, named);
    }

    private BankAccount moveRuleAccount(Transaction side) {
        if (moveRules.isEmpty()) {
            return null;
        }
        return PayeeRuleMatcher.findSegmentRule(rules, side.getPaid_to()).map(PayeeSegmentRule::getTransferAccount).orElse(null);
    }

    private boolean isCardPaymentReceived(Transaction in) {
        if (in.getAccount().getAccountType() != BankAccountType.CREDIT_CARD) {
            return false;
        }
        String payee = upper(in.getPaid_to());
        return payee.contains("DIRECT DEBIT")
                || (payee.contains("PAYMENT") && (payee.contains("RECEIVED") || payee.contains("THANK")));
    }

    private boolean namesBank(Transaction side, BankAccount other) {
        String bank = upper(other.getBankName()).trim();
        if (bank.isEmpty()) {
            return false;
        }
        String payee = upper(side.getPaid_to());
        return payee.contains(bank) || (bank.equals("AMERICAN EXPRESS") && payee.contains("AMEX"));
    }

    // Any segment, or a type other than Transfer, is a choice that matching leaves alone.
    private boolean isUncategorised(Transaction transaction) {
        if (transaction.isMove()) {
            return true;
        }
        boolean noSegment = transaction.getSegment() == null || UNDEFINED_SEGMENT_NAME.equalsIgnoreCase(transaction.getSegment());
        return noSegment && (!transaction.hasChosenType() || transaction.getType() == TransactionType.TRANSFER);
    }

    private String upper(String text) {
        return text == null ? "" : text.toUpperCase(Locale.ROOT);
    }
}
