package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.PayeeSegmentRule;
import com.dto.Transaction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoveMatcherTest {

    private static final LocalDate FRIDAY = LocalDate.of(2026, 3, 6);
    private static final String THANK_YOU = "PAYMENT RECEIVED - THANK YOU";

    private int nextId = 1;
    private final BankAccount everyday = account(1, BankAccountType.CURRENT, "Barclays");
    private final BankAccount gold = account(2, BankAccountType.CREDIT_CARD, "American Express");
    private final BankAccount blue = account(3, BankAccountType.CREDIT_CARD, "American Express");
    private final BankAccount savings = account(4, BankAccountType.SAVINGS, "Chase");
    private final List<PayeeSegmentRule> rules = new ArrayList<>();
    private final List<Transaction> transactions = new ArrayList<>();

    private static BankAccount account(int id, BankAccountType type, String bank) {
        BankAccount account = new BankAccount("Account " + id, null, null, BigDecimal.ZERO, FRIDAY);
        account.setId(id);
        account.setAccountType(type);
        account.setBankName(bank);
        return account;
    }

    private Transaction add(BankAccount account, int daysLater, String amount, String payee) {
        Transaction transaction = new Transaction(FRIDAY.plusDays(daysLater), account, new BigDecimal(amount), "", payee, "");
        transaction.setId(nextId++);
        transactions.add(transaction);
        return transaction;
    }

    private void moveRule(String payee, BankAccount account) {
        PayeeSegmentRule rule = new PayeeSegmentRule(payee, "Undefined");
        rule.setTransferAccount(account);
        rules.add(rule);
    }

    private MoveMatcher matcher() {
        return new MoveMatcher(rules, pair -> false);
    }

    private List<MoveMatcher.Pair> clear() {
        return matcher().clearPairs(transactions);
    }

    @Test
    void aCardPaymentIsMatchedToTheCardItArrivedOnWithoutAnyRule() {
        Transaction out = add(everyday, 0, "-250.00", "AMERICAN EXPRESS 3773");
        Transaction in = add(blue, 5, "250", THANK_YOU);

        assertEquals(List.of(new MoveMatcher.Pair(out, in)), clear());
    }

    @Test
    void aRulesGuessIsOverriddenByTheCardThatMatches() {
        moveRule("AMERICAN EXPRESS", gold);
        Transaction out = add(everyday, 0, "-250.00", "AMERICAN EXPRESS");
        out.setTransferAccount(gold);
        Transaction in = add(blue, 2, "250.00", THANK_YOU);

        assertEquals(List.of(new MoveMatcher.Pair(out, in)), clear());
    }

    @Test
    void anAccountYouChoseYourselfIsNotOverridden() {
        Transaction out = add(everyday, 0, "-250.00", "AMERICAN EXPRESS");
        out.setTransferAccount(gold);
        add(blue, 2, "250.00", THANK_YOU);

        assertTrue(clear().isEmpty());
        assertTrue(matcher().possiblePairs(transactions).isEmpty());
    }

    @Test
    void paymentsToTwoCardsWithTheSamePayeeEachFindTheirOwn() {
        moveRule("AMERICAN EXPRESS", gold);
        Transaction toGold = add(everyday, 0, "-250.00", "AMERICAN EXPRESS");
        Transaction toBlue = add(everyday, 0, "-90.10", "AMERICAN EXPRESS");
        toGold.setTransferAccount(gold);
        toBlue.setTransferAccount(gold);
        Transaction onBlue = add(blue, 1, "90.10", THANK_YOU);
        Transaction onGold = add(gold, 1, "250.00", THANK_YOU);

        List<MoveMatcher.Pair> pairs = clear();

        assertEquals(2, pairs.size());
        assertTrue(pairs.contains(new MoveMatcher.Pair(toGold, onGold)));
        assertTrue(pairs.contains(new MoveMatcher.Pair(toBlue, onBlue)));
    }

    @Test
    void theSameAmountOnTwoCardsIsSuggestedRatherThanLinked() {
        add(everyday, 0, "-100.00", "AMEX");
        add(gold, 1, "100.00", THANK_YOU);
        add(blue, 1, "100.00", THANK_YOU);

        assertTrue(clear().isEmpty());
        assertEquals(1, matcher().possiblePairs(transactions).size());
    }

    @Test
    void sameSizedPaymentsToBothCardsAreAllLinkedOnceARuleNamesOne() {
        moveRule("AMEX", gold);
        add(everyday, 0, "-100.00", "AMEX").setTransferAccount(gold);
        add(everyday, 0, "-100.00", "AMEX").setTransferAccount(gold);
        add(gold, 1, "100.00", THANK_YOU);
        add(blue, 1, "100.00", THANK_YOU);

        assertEquals(2, clear().size());
    }

    @Test
    void aRefundThatHappensToMatchAPurchaseIsNotLinked() {
        add(everyday, 0, "-20.00", "BOOTS");
        add(gold, 0, "20.00", "AMAZON REFUND");

        assertTrue(clear().isEmpty());
        assertEquals(1, matcher().possiblePairs(transactions).size());
    }

    @Test
    void aCardPaymentWithTwoPossiblePaymentsOutIsSuggestedRatherThanLinked() {
        add(everyday, -2, "-120.00", "BLUE CARD PAYMENT");
        add(everyday, 0, "-120.00", "CURRYS");
        add(gold, 0, "120.00", THANK_YOU);

        assertTrue(clear().isEmpty());
        assertEquals(1, matcher().possiblePairs(transactions).size());
    }

    @Test
    void theCardPaymentNamingTheCardIsChosenOverAPurchaseOnANearerDate() {
        Transaction payment = add(everyday, -2, "-120.00", "AMEX");
        add(everyday, 0, "-120.00", "CURRYS");
        Transaction in = add(gold, 0, "120.00", THANK_YOU);

        assertEquals(List.of(new MoveMatcher.Pair(payment, in)), clear());
    }

    @Test
    void aTransactionGivenASegmentIsLeftAlone() {
        add(everyday, 0, "-250.00", "AMEX").setSegment("Shopping");
        add(gold, 1, "250.00", THANK_YOU);

        assertTrue(clear().isEmpty());
    }

    @Test
    void regularPaymentsOfTheSameAmountPairWithTheNearestDate() {
        Transaction first = add(everyday, 0, "-50.00", "AMEX");
        Transaction second = add(everyday, 3, "-50.00", "AMEX");
        Transaction firstIn = add(gold, 1, "50.00", THANK_YOU);
        Transaction secondIn = add(gold, 4, "50.00", THANK_YOU);

        List<MoveMatcher.Pair> pairs = clear();

        assertEquals(2, pairs.size());
        assertTrue(pairs.contains(new MoveMatcher.Pair(first, firstIn)));
        assertTrue(pairs.contains(new MoveMatcher.Pair(second, secondIn)));
    }

    @Test
    void datesTooFarApartOrDismissedPairsArentMatched() {
        add(everyday, 0, "-250.00", "AMEX");
        add(gold, 6, "250.00", THANK_YOU);
        assertTrue(clear().isEmpty());

        add(everyday, 0, "-70.00", "CHASE");
        add(savings, 1, "70.00", "FROM EVERYDAY");
        assertEquals(1, clear().size());
        assertTrue(new MoveMatcher(rules, pair -> true).possiblePairs(transactions).isEmpty());
    }

    @Test
    void aSideTheAppAddedForAGuessCanBeReplacedButARealLinkCant() {
        moveRule("AMEX", gold);
        Transaction out = add(everyday, 0, "-250.00", "AMEX");
        out.setTransferAccount(gold);
        Transaction side = new Transaction(FRIDAY, gold, new BigDecimal("250.00"), "Transfer", "Everyday", "");
        side.setAddedByApp(true);
        out.setLinkedTransaction(side);
        Transaction in = add(blue, 1, "250.00", THANK_YOU);

        assertTrue(matcher().couldBeTheSameMove(out, in));
        side.setAddedByApp(false);
        assertFalse(matcher().couldBeTheSameMove(out, in));
    }
}
