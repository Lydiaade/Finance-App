package com.service;

import com.dto.BankAccount;
import com.dto.PayeeMatchType;
import com.dto.PayeeSegmentRule;
import com.dto.Segment;
import com.dto.Transaction;
import com.dto.request.NewPayeeRuleRequest;
import com.dto.request.UpdatePayeeRuleRequest;
import com.dto.response.PayeeRuleResponse;
import com.dto.request.NewTransactionRequest;
import com.dto.request.UpdateTransactionSegmentRequest;
import com.dto.response.NewPayeeRuleResponse;
import com.helper.CSVHelper;
import com.helper.CsvParseResult;
import com.repository.AccountRepository;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.SegmentRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({PayeeRuleService.class, CSVHelper.class, TransactionService.class, SegmentService.class, BudgetService.class, TransferService.class})
class PayeeRuleIntegrationTest {

    private static final String HEADER = "Date,Account,Amount,Memo\n";

    @Autowired
    private PayeeRuleService payeeRuleService;

    @Autowired
    private CSVHelper csvHelper;

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private SegmentService segmentService;

    @Autowired
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AccountRepository accountRepository;

    private BankAccount account;

    @BeforeEach
    void setUp() {
        account = accountRepository.save(new BankAccount("Current", "SORT", "NUMBER", BigDecimal.ZERO, LocalDate.of(2026, 1, 1)));
        segmentRepository.save(new Segment("Supermarket"));
        segmentRepository.save(new Segment("Car"));
        segmentRepository.save(new Segment("Eating out"));
        segmentRepository.save(new Segment("Transport"));
        segmentRepository.save(new Segment("Shopping"));
        segmentRepository.save(new Segment("Personal care"));
    }

    private String importedSegment(String payee) throws Exception {
        CsvParseResult result = csvHelper.parseTransactions(HEADER + "01/04/2026,SORT NUMBER,-10," + payee + "\n", account);
        return result.rows().get(0).transaction().getSegment();
    }

    private NewPayeeRuleRequest rule(String pattern, String segment, boolean apply) {
        return new NewPayeeRuleRequest(pattern, segment, apply);
    }

    private Transaction saveTransaction(String payee, String segment) {
        Transaction transaction = new Transaction(LocalDate.of(2026, 3, 1), account, new BigDecimal("-5"), null, payee, "");
        transaction.setSegment(segment);
        return transactionRepository.save(transaction);
    }

    @Test
    void oneContainsRuleCategorisesEveryMatchingPayeeOnImportIgnoringCase() throws Exception {
        payeeRuleService.createContainsRule(rule("asda", "Supermarket", false));

        assertEquals("Supermarket", importedSegment("ASDA STORES 4521"));
        assertEquals("Supermarket", importedSegment("Asda Superstore"));
        assertEquals("Undefined", importedSegment("TESCO STORES"));
    }

    @Test
    void anExactRuleWinsOverAContainsRule() throws Exception {
        payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));
        payeeSegmentRuleRepository.save(new PayeeSegmentRule("ASDA PETROL", "Car"));

        assertEquals("Car", importedSegment("ASDA PETROL"));
        assertEquals("Supermarket", importedSegment("ASDA PETROL 2"));
    }

    @Test
    void theLongestMatchingContainsRuleWins() throws Exception {
        payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));
        payeeRuleService.createContainsRule(rule("ASDA PETROL", "Car", false));

        assertEquals("Car", importedSegment("ASDA PETROL 123"));
        assertEquals("Supermarket", importedSegment("ASDA 123"));
    }

    @Test
    void aManualTransactionUsesAContainsRule() {
        payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));

        String segment = transactionService.addManualTransaction(new NewTransactionRequest(
                LocalDate.now(), account.getId(), new BigDecimal("-12"), null, "ASDA EXPRESS", "", null)).segment();

        assertEquals("Supermarket", segment);
    }

    @Test
    void editingASegmentSavesAnExactRuleWithoutTouchingAContainsRuleWithTheSameText() throws FileNotFoundException {
        payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));
        Transaction transaction = saveTransaction("ASDA", "Undefined");

        transactionService.updateTransactionSegment(transaction.getId(), new UpdateTransactionSegmentRequest("Eating out", false));

        List<PayeeSegmentRule> rules = payeeSegmentRuleRepository.findAll();
        assertEquals(2, rules.size());
        PayeeSegmentRule contains = payeeSegmentRuleRepository.findAllByMatchType(PayeeMatchType.CONTAINS).get(0);
        assertEquals("Supermarket", contains.getSegment());
        assertEquals("Eating out", payeeSegmentRuleRepository.findByPaidTo("ASDA").orElseThrow().getSegment());
    }

    @Test
    void previewCountsOnlyUncategorisedMatches() {
        saveTransaction("ASDA STORES 1", "Undefined");
        saveTransaction("asda stores 2", "Undefined");
        saveTransaction("ASDA STORES 3", "Eating out");
        saveTransaction("TESCO", "Undefined");

        assertEquals(2, payeeRuleService.previewContainsRule("ASDA").matchingUncategorisedCount());
    }

    @Test
    void applyingTheRuleOnlyFillsInUncategorisedTransactions() {
        Transaction uncategorised = saveTransaction("ASDA STORES 1", "Undefined");
        Transaction chosen = saveTransaction("ASDA STORES 2", "Eating out");

        NewPayeeRuleResponse response = payeeRuleService.createContainsRule(rule(" ASDA ", "supermarket", true));

        assertEquals(1, response.updatedTransactionCount());
        assertEquals("ASDA", response.rule().pattern());
        assertEquals("Supermarket", response.rule().segment());
        assertEquals("Supermarket", transactionRepository.findById(uncategorised.getId()).orElseThrow().getSegment());
        assertEquals("Eating out", transactionRepository.findById(chosen.getId()).orElseThrow().getSegment());
    }

    @Test
    void notApplyingLeavesExistingTransactionsAlone() {
        Transaction uncategorised = saveTransaction("ASDA STORES 1", "Undefined");

        NewPayeeRuleResponse response = payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));

        assertEquals(0, response.updatedTransactionCount());
        assertEquals("Undefined", transactionRepository.findById(uncategorised.getId()).orElseThrow().getSegment());
    }

    @Test
    void savingTheSamePatternAgainChangesTheExistingRule() {
        payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));
        payeeRuleService.createContainsRule(rule("asda", "Car", false));

        assertEquals(1, payeeRuleService.getRules().size());
        assertEquals("Car", payeeRuleService.getRules().get(0).segment());
    }

    @Test
    void aPatternShorterThanThreeCharactersIsRejected() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> payeeRuleService.createContainsRule(rule(" AS ", "Supermarket", false)));

        assertEquals("Enter at least 3 characters", exception.getMessage());
        assertThrows(IllegalArgumentException.class, () -> payeeRuleService.previewContainsRule("A"));
    }

    @Test
    void anUnknownSegmentIsRejected() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> payeeRuleService.createContainsRule(rule("ASDA", "Groceries", false)));

        assertEquals("Choose an existing segment", exception.getMessage());
    }

    @Test
    void anyRuleCanBeDeleted() throws FileNotFoundException {
        int containsId = payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false)).rule().id();
        PayeeSegmentRule exact = payeeSegmentRuleRepository.save(new PayeeSegmentRule("TESCO", "Supermarket"));

        payeeRuleService.deleteRule(containsId);
        payeeRuleService.deleteRule(exact.getId());

        assertTrue(payeeRuleService.getRules().isEmpty());
        assertThrows(FileNotFoundException.class, () -> payeeRuleService.deleteRule(exact.getId()));
    }

    @Test
    void theListHasExactAndContainsRulesWithHowOftenEachIsUsed() {
        payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));
        payeeRuleService.createContainsRule(rule("ASDA PETROL", "Transport", false));
        payeeSegmentRuleRepository.save(new PayeeSegmentRule("Boots", "Personal care"));
        saveTransaction("ASDA STORES 1", "Supermarket");
        saveTransaction("ASDA STORES 2", "Supermarket");
        saveTransaction("ASDA STORES 3", "Shopping");
        saveTransaction("ASDA PETROL 4", "Transport");
        saveTransaction("Boots", "Personal care");
        saveTransaction("Boots Online", "Personal care");

        List<PayeeRuleResponse> rules = payeeRuleService.getRules();

        assertEquals(List.of("ASDA", "ASDA PETROL", "Boots"), rules.stream().map(PayeeRuleResponse::pattern).toList());
        assertEquals(List.of(2, 1, 1), rules.stream().map(PayeeRuleResponse::timesUsed).toList());
        assertEquals(List.of(PayeeMatchType.CONTAINS, PayeeMatchType.CONTAINS, PayeeMatchType.EXACT),
                rules.stream().map(PayeeRuleResponse::matchType).toList());
    }

    @Test
    void aRulesPatternAndSegmentCanBeEditedWithoutChangingTransactions() throws FileNotFoundException {
        int id = payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false)).rule().id();
        Transaction earlier = saveTransaction("ASDA STORES 1", "Supermarket");
        saveTransaction("TESCO EXTRA", "Shopping");

        PayeeRuleResponse updated = payeeRuleService.updateRule(id, new UpdatePayeeRuleRequest(" TESCO ", "Shopping"));

        assertEquals("TESCO", updated.pattern());
        assertEquals("Shopping", updated.segment());
        assertEquals(1, updated.timesUsed());
        assertEquals("Supermarket", transactionRepository.findById(earlier.getId()).orElseThrow().getSegment());
    }

    @Test
    void anExactRuleKeepsItsTypeAndCanBeShorterThanThreeCharacters() throws FileNotFoundException {
        PayeeSegmentRule exact = payeeSegmentRuleRepository.save(new PayeeSegmentRule("Boots", "Personal care"));

        PayeeRuleResponse updated = payeeRuleService.updateRule(exact.getId(), new UpdatePayeeRuleRequest("EE", "Supermarket"));

        assertEquals(PayeeMatchType.EXACT, updated.matchType());
        assertEquals("EE", updated.pattern());
    }

    @Test
    void anEditCantCopyAnotherRulesPattern() {
        payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));
        int tesco = payeeRuleService.createContainsRule(rule("TESCO", "Supermarket", false)).rule().id();
        payeeSegmentRuleRepository.save(new PayeeSegmentRule("Boots", "Personal care"));
        PayeeSegmentRule superdrug = payeeSegmentRuleRepository.save(new PayeeSegmentRule("Superdrug", "Personal care"));

        IllegalArgumentException contains = assertThrows(IllegalArgumentException.class,
                () -> payeeRuleService.updateRule(tesco, new UpdatePayeeRuleRequest("asda", "Supermarket")));
        IllegalArgumentException exact = assertThrows(IllegalArgumentException.class,
                () -> payeeRuleService.updateRule(superdrug.getId(), new UpdatePayeeRuleRequest("Boots", "Personal care")));

        assertEquals("There's already a rule for asda", contains.getMessage());
        assertEquals("There's already a rule for Boots", exact.getMessage());
    }

    @Test
    void editingChecksThePatternSegmentAndRule() {
        int id = payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false)).rule().id();

        assertThrows(IllegalArgumentException.class, () -> payeeRuleService.updateRule(id, new UpdatePayeeRuleRequest("AS", "Supermarket")));
        assertThrows(IllegalArgumentException.class, () -> payeeRuleService.updateRule(id, new UpdatePayeeRuleRequest("ASDA", "Nowhere")));
        assertThrows(FileNotFoundException.class, () -> payeeRuleService.updateRule(9999, new UpdatePayeeRuleRequest("ASDA", "Supermarket")));
    }

    @Test
    void renamingASegmentUpdatesItsContainsRules() throws FileNotFoundException {
        payeeRuleService.createContainsRule(rule("ASDA", "Supermarket", false));
        int supermarketId = segmentRepository.findByNameIgnoreCase("Supermarket").orElseThrow().getId();

        segmentService.renameSegment(supermarketId, "Groceries");

        assertEquals("Groceries", payeeRuleService.getRules().get(0).segment());
    }

    @Test
    void aRuleCanMoveAPayeesMoneyToAnAccountAndFillInUncategorisedPayments() throws FileNotFoundException {
        BankAccount savings = new BankAccount("Rainy day", null, null, BigDecimal.ZERO, LocalDate.of(2026, 1, 1));
        savings.setAccountType(com.dto.BankAccountType.SAVINGS);
        savings = accountRepository.save(savings);
        Transaction payment = saveTransaction("RAINY DAY POT", "Undefined");

        NewPayeeRuleResponse response = payeeRuleService.createContainsRule(new NewPayeeRuleRequest("RAINY DAY", null, true, savings.getId()));

        assertEquals(1, response.updatedTransactionCount());
        assertEquals("Rainy day", response.rule().transferAccountName());
        Transaction moved = transactionRepository.findById(payment.getId()).orElseThrow();
        assertEquals(savings.getId(), moved.getTransferAccount().getId());
        assertEquals(1, payeeRuleService.getRules().get(0).timesUsed());

        PayeeRuleResponse backToSegment = payeeRuleService.updateRule(response.rule().id(), new UpdatePayeeRuleRequest("RAINY DAY", "Supermarket"));
        assertEquals("Supermarket", backToSegment.segment());
        assertEquals(null, backToSegment.transferAccountId());
    }
}
