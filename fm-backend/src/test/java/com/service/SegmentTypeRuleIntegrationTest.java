package com.service;

import com.dto.BankAccount;
import com.dto.PayeeSegmentRule;
import com.dto.PayeeTypeRule;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.NewPayeeRuleRequest;
import com.dto.request.NewTransactionRequest;
import com.dto.request.UpdateTransactionSegmentRequest;
import com.helper.CSVHelper;
import com.repository.AccountRepository;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.PayeeTypeRuleRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({TransactionService.class, SegmentService.class, BudgetService.class, CSVHelper.class, PayeeRuleService.class, TransferService.class})
class SegmentTypeRuleIntegrationTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private SegmentService segmentService;

    @Autowired
    private CSVHelper csvHelper;

    @Autowired
    private PayeeRuleService payeeRuleService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Autowired
    private PayeeTypeRuleRepository payeeTypeRuleRepository;

    private BankAccount account;

    @BeforeEach
    void setUp() {
        segmentService.ensureStartingSegments();
        account = accountRepository.save(new BankAccount("Current", "SORT", "NUMBER", BigDecimal.ZERO, LocalDate.of(2026, 1, 1)));
    }

    private Transaction saved(String payee, String amount) {
        return transactionRepository.save(new Transaction(LocalDate.of(2026, 3, 1), account, new BigDecimal(amount), "Debit", payee, ""));
    }

    private Transaction reload(Transaction transaction) {
        return transactionRepository.findById(transaction.getId()).orElseThrow();
    }

    @Test
    void choosingASavingsSegmentMakesItATransferAndMovingItBackUndoesThat() throws FileNotFoundException {
        Transaction move = saved("RAINY DAY", "-500");

        transactionService.updateTransactionSegment(move.getId(), new UpdateTransactionSegmentRequest("Savings", false));
        assertEquals(TransactionType.TRANSFER, reload(move).getType());

        transactionService.updateTransactionSegment(move.getId(), new UpdateTransactionSegmentRequest("Supermarket", false));
        assertEquals(TransactionType.SPENDING, reload(move).getType());
    }

    @Test
    void aCardPaymentSegmentMakesItATransfer() throws FileNotFoundException {
        Transaction payment = saved("BARCLAYCARD", "-300");

        transactionService.updateTransactionSegment(payment.getId(), new UpdateTransactionSegmentRequest("Credit card payment", false));

        assertEquals(TransactionType.TRANSFER, reload(payment).getType());
    }

    @Test
    void updatingThePayeesOtherTransactionsMakesThemTransfersToo() throws FileNotFoundException {
        Transaction first = saved("RAINY DAY", "-500");
        Transaction second = saved("RAINY DAY", "-200");

        transactionService.updateTransactionSegment(first.getId(), new UpdateTransactionSegmentRequest("Savings", true));

        assertEquals(TransactionType.TRANSFER, reload(second).getType());
    }

    @Test
    void aTransferMovedBetweenOrdinarySegmentsKeepsItsType() throws FileNotFoundException {
        Transaction gift = saved("FRIEND", "-50");
        gift.setType(TransactionType.TRANSFER);
        transactionRepository.save(gift);

        transactionService.updateTransactionSegment(gift.getId(), new UpdateTransactionSegmentRequest("Other", false));

        assertEquals(TransactionType.TRANSFER, reload(gift).getType());
    }

    @Test
    void thePayeesTypeRuleStillWinsWhenTheSegmentChanges() throws FileNotFoundException {
        payeeTypeRuleRepository.save(new PayeeTypeRule("VANGUARD", TransactionType.SPENDING));
        Transaction investment = saved("VANGUARD", "-550");

        transactionService.updateTransactionSegment(investment.getId(), new UpdateTransactionSegmentRequest("Investments", false));

        assertEquals(TransactionType.SPENDING, reload(investment).getType());
    }

    @Test
    void aPayeeTypedAsATransferStaysOneWhenMovedOutOfSavings() throws FileNotFoundException {
        payeeTypeRuleRepository.save(new PayeeTypeRule("MY MONZO", TransactionType.TRANSFER));
        Transaction move = saved("MY MONZO", "-100");
        transactionService.updateTransactionSegment(move.getId(), new UpdateTransactionSegmentRequest("Savings", false));

        transactionService.updateTransactionSegment(move.getId(), new UpdateTransactionSegmentRequest("Other", false));

        assertEquals(TransactionType.TRANSFER, reload(move).getType());
    }

    @Test
    void untickingAlwaysUseThisSavesNoPayeeRule() throws FileNotFoundException {
        Transaction boots = saved("Boots", "-12.40");

        transactionService.updateTransactionSegment(boots.getId(), new UpdateTransactionSegmentRequest("Personal care", false, false));

        assertEquals("Personal care", reload(boots).getSegment());
        assertTrue(payeeSegmentRuleRepository.findByPaidTo("Boots").isEmpty());

        transactionService.updateTransactionSegment(boots.getId(), new UpdateTransactionSegmentRequest("Personal care", false, null));
        assertEquals("Personal care", payeeSegmentRuleRepository.findByPaidTo("Boots").orElseThrow().getSegment());
    }

    @Test
    void aManualTransactionInASavingsSegmentIsATransferUnlessATypeIsChosen() {
        TransactionType automatic = transactionService.addManualTransaction(new NewTransactionRequest(
                LocalDate.now(), account.getId(), new BigDecimal("-100"), "Savings", "POT", "", null)).type();
        TransactionType chosen = transactionService.addManualTransaction(new NewTransactionRequest(
                LocalDate.now(), account.getId(), new BigDecimal("-100"), "Savings", "POT", "", TransactionType.SPENDING)).type();

        assertEquals(TransactionType.TRANSFER, automatic);
        assertEquals(TransactionType.SPENDING, chosen);
    }

    @Test
    void thePayeesOwnTypeRuleStillWinsOverTheSegment() {
        payeeTypeRuleRepository.save(new PayeeTypeRule("POT", TransactionType.SPENDING));

        TransactionType type = transactionService.addManualTransaction(new NewTransactionRequest(
                LocalDate.now(), account.getId(), new BigDecimal("-100"), "Savings", "POT", "", null)).type();

        assertEquals(TransactionType.SPENDING, type);
    }

    @Test
    void anImportedPaymentGivenASavingsSegmentByAPayeeRuleIsATransfer() throws Exception {
        payeeSegmentRuleRepository.save(new PayeeSegmentRule("RAINY DAY", "Savings"));

        Transaction imported = csvHelper.parseTransactions("Date,Account,Amount,Memo\n01/03/2026,SORT NUMBER,-500,RAINY DAY\n", account)
                .rows().get(0).transaction();

        assertEquals("Savings", imported.getSegment());
        assertEquals(TransactionType.TRANSFER, imported.getType());
    }

    @Test
    void aContainsRuleThatFillsInSavingsMakesThoseTransfers() {
        Transaction move = saved("RAINY DAY POT", "-500");

        payeeRuleService.createContainsRule(new NewPayeeRuleRequest("RAINY DAY", "Savings", true));

        assertEquals(TransactionType.TRANSFER, reload(move).getType());
    }
}
