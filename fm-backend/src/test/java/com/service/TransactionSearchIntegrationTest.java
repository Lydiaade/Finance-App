package com.service;

import com.dto.BankAccount;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.response.TransactionRowResponse;
import com.repository.AccountRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest
@Import({TransactionService.class, SegmentService.class, BudgetService.class, TransferService.class})
class TransactionSearchIntegrationTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    private BankAccount everyday;
    private BankAccount card;

    @BeforeEach
    void setUp() {
        everyday = accountRepository.save(new BankAccount("Everyday account", "11", "111", BigDecimal.ZERO, LocalDate.of(2026, 1, 1)));
        card = accountRepository.save(new BankAccount("Credit card", "22", "222", BigDecimal.ZERO, LocalDate.of(2026, 1, 1)));
        add(everyday, "2026-12-20", "-42.18", "ASDA STORES 1204", "Weekly shop", "Supermarket");
        add(everyday, "2026-12-19", "-8.10", "TfL Travel", "", "Transport");
        add(card, "2026-12-18", "-6.45", "Pret A Manger", "", "Eating out");
        add(everyday, "2026-12-10", "-12.40", "Boots", "", "Undefined");
        add(everyday, "2026-11-28", "-39.99", "Asda Petrol", "", "Transport");
        add(card, "2026-12-02", "-5.00", "100% Cotton Co", "", "Shopping");
    }

    private void add(BankAccount account, String date, String amount, String payee, String memo, String segment) {
        Transaction transaction = new Transaction(LocalDate.parse(date), account, new BigDecimal(amount), "Debit", payee, memo);
        transaction.setSegment(segment);
        transactionRepository.save(transaction);
    }

    private List<String> payees(Page<TransactionRowResponse> page) {
        return page.getContent().stream().map(TransactionRowResponse::paid_to).toList();
    }

    private Page<TransactionRowResponse> search(String search, YearMonth month, Integer accountId, String segment, Boolean uncategorised) {
        return transactionService.searchTransactions(0, 25, search, month, accountId, segment, uncategorised);
    }

    @Test
    void anyTransactionCanBeFoundByPayeeMonthAccountOrSegment() {
        assertEquals(List.of("ASDA STORES 1204", "Asda Petrol"), payees(search("asda", null, null, null, null)));
        assertEquals(List.of("Asda Petrol"), payees(search(null, YearMonth.of(2026, 11), null, null, null)));
        assertEquals(List.of("Pret A Manger", "100% Cotton Co"), payees(search(null, null, card.getId(), null, null)));
        assertEquals(List.of("TfL Travel", "Asda Petrol"), payees(search(null, null, null, "Transport", null)));
        assertEquals(List.of("Asda Petrol"), payees(search("asda", null, everyday.getId(), "Transport", null)));
    }

    @Test
    void searchAlsoMatchesTheMemoAndTreatsWildcardsAsText() {
        assertEquals(List.of("ASDA STORES 1204"), payees(search("WEEKLY", null, null, null, null)));
        assertEquals(List.of("100% Cotton Co"), payees(search("100%", null, null, null, null)));
        assertEquals(List.of(), payees(search("_", null, null, null, null)));
    }

    @Test
    void uncategorisedCanBeShownAloneOrLeftOut() {
        assertEquals(List.of("Boots"), payees(search(null, DECEMBER, null, null, true)));
        assertEquals(4, search(null, DECEMBER, null, null, false).getTotalElements());
    }

    @Test
    void aMissingOrDifferentlyCasedUndefinedSegmentStillCountsAsUncategorised() {
        add(everyday, "2026-12-11", "-3.00", "Corner shop", "", "undefined");
        add(everyday, "2026-12-12", "-4.00", "Market stall", "", null);

        assertEquals(List.of("Market stall", "Corner shop", "Boots"), payees(search(null, DECEMBER, null, null, true)));
        assertEquals(4, search(null, DECEMBER, null, null, false).getTotalElements());
    }

    @Test
    void resultsAreNewestFirstWithTheAccountNameAndArePaged() {
        Page<TransactionRowResponse> first = transactionService.searchTransactions(0, 2, null, null, null, null, null);
        Page<TransactionRowResponse> second = transactionService.searchTransactions(1, 2, null, null, null, null, null);

        assertEquals(6, first.getTotalElements());
        assertEquals(List.of("ASDA STORES 1204", "TfL Travel"), payees(first));
        assertEquals(List.of("Pret A Manger", "Boots"), payees(second));
        assertEquals("Credit card", second.getContent().get(0).accountName());
        assertEquals(TransactionType.SPENDING, second.getContent().get(0).type());
    }

    @Test
    void pageAndSizeMustBeSensible() {
        assertThrows(IllegalArgumentException.class, () -> transactionService.searchTransactions(-1, 25, null, null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> transactionService.searchTransactions(0, 0, null, null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> transactionService.searchTransactions(0, 101, null, null, null, null, null));
    }
}
