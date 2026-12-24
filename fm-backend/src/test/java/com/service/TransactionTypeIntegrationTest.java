package com.service;

import com.dto.BankAccount;
import com.dto.MonthlyTransactionTotal;
import com.dto.PayeeTypeRule;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.NewTransactionRequest;
import com.dto.request.UpdateTransactionTypeRequest;
import com.dto.response.TransactionResponse;
import com.dto.response.UpdateTransactionTypeResponse;
import com.repository.AccountRepository;
import com.repository.PayeeTypeRuleRepository;
import com.repository.TransactionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Dictionary;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({TransactionService.class, SegmentService.class, BudgetService.class, FinanceManagerService.class, AccountService.class})
class TransactionTypeIntegrationTest {

    private static final LocalDate OPENING_DATE = LocalDate.now().minusMonths(2).withDayOfMonth(1);

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private FinanceManagerService financeManagerService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private PayeeTypeRuleRepository payeeTypeRuleRepository;

    @Autowired
    private EntityManager entityManager;

    private BankAccount newAccount(String name, String opening) {
        return accountRepository.save(new BankAccount(name, name + "-SORT", name + "-NUM", new BigDecimal(opening), OPENING_DATE));
    }

    private Transaction addTransaction(BankAccount account, LocalDate date, String amount, String paidTo) {
        return transactionRepository.save(new Transaction(date, account, new BigDecimal(amount), "Funds Transfer", paidTo, ""));
    }

    private Transaction reload(Transaction transaction) {
        entityManager.flush();
        entityManager.clear();
        return transactionRepository.findById(transaction.getId()).orElseThrow();
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void movingMoneyToSavingsChangesBothBalancesAndLeavesSpendingUnchanged() throws FileNotFoundException {
        BankAccount current = newAccount("current", "3000");
        BankAccount savings = newAccount("savings", "1000");
        LocalDate day = LocalDate.now().withDayOfMonth(1);
        addTransaction(current, day, "-40", "SUPERMARKET");
        addTransaction(current, day, "2000", "EMPLOYER");

        Dictionary<String, BigDecimal> before = financeManagerService.getAccountOverview();
        BigDecimal monthBefore = thisMonthTotal(current);

        Transaction out = addTransaction(current, day.plusDays(1), "-500", "MOVE TO SAVINGS");
        Transaction in = addTransaction(savings, day.plusDays(1), "500", "FROM CURRENT");
        transactionService.updateTransactionType(out.getId(), new UpdateTransactionTypeRequest(TransactionType.TRANSFER, false));
        transactionService.updateTransactionType(in.getId(), new UpdateTransactionTypeRequest(TransactionType.TRANSFER, false));

        assertMoney("4460", accountService.getAccountBalance(current.getId()).currentBalance());
        assertMoney("1500", accountService.getAccountBalance(savings.getId()).currentBalance());

        Dictionary<String, BigDecimal> after = financeManagerService.getAccountOverview();
        assertMoney(before.get("totalSpending").toPlainString(), after.get("totalSpending"));
        assertMoney(before.get("totalIncome").toPlainString(), after.get("totalIncome"));
        assertMoney("0", after.get("netTransfers"));
        assertMoney(monthBefore.toPlainString(), thisMonthTotal(current));
    }

    private BigDecimal thisMonthTotal(BankAccount account) {
        List<MonthlyTransactionTotal> months = accountService.getAccountAnnualMonthlyTransactions(account.getId());
        return months.get(months.size() - 1).getTotal();
    }

    @Test
    void overviewSplitsIncomeSpendingAndTransfersAndStillAddsUp() {
        BankAccount current = newAccount("current", "100");
        addTransaction(current, OPENING_DATE.plusDays(1), "2000", "EMPLOYER");
        addTransaction(current, OPENING_DATE.plusDays(2), "-300", "SHOP");
        Transaction refund = addTransaction(current, OPENING_DATE.plusDays(3), "20", "SHOP REFUND");
        refund.setType(TransactionType.SPENDING);
        Transaction toCard = addTransaction(current, OPENING_DATE.plusDays(4), "-250", "CARD PAYMENT");
        toCard.setType(TransactionType.TRANSFER);
        transactionRepository.saveAll(List.of(refund, toCard));

        Dictionary<String, BigDecimal> overview = financeManagerService.getAccountOverview();

        assertMoney("100", overview.get("startingBalance"));
        assertMoney("2000", overview.get("totalIncome"));
        assertMoney("280", overview.get("totalSpending"));
        assertMoney("-250", overview.get("netTransfers"));
        assertMoney("1570", overview.get("currentBalance"));
    }

    @Test
    void settingATypeUpdatesTheTransactionAndRemembersItForThePayee() throws FileNotFoundException {
        BankAccount current = newAccount("current", "0");
        Transaction transaction = addTransaction(current, OPENING_DATE.plusDays(1), "-250", "BARCLAYCARD");
        Transaction other = addTransaction(current, OPENING_DATE.plusDays(30), "-100", "BARCLAYCARD");

        UpdateTransactionTypeResponse response = transactionService.updateTransactionType(
                transaction.getId(), new UpdateTransactionTypeRequest(TransactionType.TRANSFER, false));

        assertEquals(TransactionType.TRANSFER, response.transaction().type());
        assertEquals(0, response.updatedTransactionCount());
        assertEquals(TransactionType.TRANSFER, reload(transaction).getType());
        assertEquals(TransactionType.SPENDING, reload(other).getType());
        assertEquals(TransactionType.TRANSFER, payeeTypeRuleRepository.findByPaidTo("BARCLAYCARD").orElseThrow().getType());
    }

    @Test
    void applyToExistingUpdatesEveryOtherTransactionFromThePayeeOnAnyAccount() throws FileNotFoundException {
        BankAccount current = newAccount("current", "0");
        BankAccount joint = newAccount("joint", "0");
        Transaction transaction = addTransaction(current, OPENING_DATE.plusDays(1), "-250", "BARCLAYCARD");
        Transaction sameAccount = addTransaction(current, OPENING_DATE.plusDays(30), "-100", "BARCLAYCARD");
        Transaction otherAccount = addTransaction(joint, OPENING_DATE.plusDays(31), "-75", "BARCLAYCARD");
        Transaction otherPayee = addTransaction(current, OPENING_DATE.plusDays(32), "-5", "SHOP");

        UpdateTransactionTypeResponse response = transactionService.updateTransactionType(
                transaction.getId(), new UpdateTransactionTypeRequest(TransactionType.TRANSFER, true));

        assertEquals(2, response.updatedTransactionCount());
        assertEquals(TransactionType.TRANSFER, reload(sameAccount).getType());
        assertEquals(TransactionType.TRANSFER, reload(otherAccount).getType());
        assertEquals(TransactionType.SPENDING, reload(otherPayee).getType());
    }

    @Test
    void changingTheTypeAgainUpdatesTheExistingPayeeRule() throws FileNotFoundException {
        BankAccount current = newAccount("current", "0");
        Transaction transaction = addTransaction(current, OPENING_DATE.plusDays(1), "-250", "BARCLAYCARD");

        transactionService.updateTransactionType(transaction.getId(), new UpdateTransactionTypeRequest(TransactionType.TRANSFER, false));
        transactionService.updateTransactionType(transaction.getId(), new UpdateTransactionTypeRequest(TransactionType.SPENDING, false));

        List<PayeeTypeRule> rules = payeeTypeRuleRepository.findAll();
        assertEquals(1, rules.size());
        assertEquals(TransactionType.SPENDING, rules.get(0).getType());
    }

    @Test
    void aTransactionWithNoPayeeChangesAloneAndSavesNoRule() throws FileNotFoundException {
        BankAccount current = newAccount("current", "0");
        Transaction blank = addTransaction(current, OPENING_DATE.plusDays(1), "-10", "");
        Transaction otherBlank = addTransaction(current, OPENING_DATE.plusDays(2), "-20", "");

        UpdateTransactionTypeResponse response = transactionService.updateTransactionType(
                blank.getId(), new UpdateTransactionTypeRequest(TransactionType.TRANSFER, true));

        assertEquals(0, response.updatedTransactionCount());
        assertEquals(TransactionType.TRANSFER, reload(blank).getType());
        assertEquals(TransactionType.SPENDING, reload(otherBlank).getType());
        assertTrue(payeeTypeRuleRepository.findAll().isEmpty());
    }

    @Test
    void updatingWithoutATypeIsRejected() {
        BankAccount current = newAccount("current", "0");
        Transaction transaction = addTransaction(current, OPENING_DATE.plusDays(1), "-250", "BARCLAYCARD");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> transactionService.updateTransactionType(transaction.getId(), new UpdateTransactionTypeRequest(null, true)));

        assertEquals("Type is required", exception.getMessage());
        assertTrue(payeeTypeRuleRepository.findAll().isEmpty());
    }

    @Test
    void updatingAnUnknownTransactionThrowsNotFound() {
        assertThrows(FileNotFoundException.class,
                () -> transactionService.updateTransactionType(999999, new UpdateTransactionTypeRequest(TransactionType.TRANSFER, false)));
    }

    @Test
    void aManualTransactionUsesThePayeeRuleWhenNoTypeIsChosen() {
        BankAccount current = newAccount("current", "0");
        payeeTypeRuleRepository.save(new PayeeTypeRule("BARCLAYCARD", TransactionType.TRANSFER));

        TransactionResponse response = transactionService.addManualTransaction(new NewTransactionRequest(
                LocalDate.now(), current.getId(), new BigDecimal("-250"), null, "BARCLAYCARD", "", null));

        assertEquals(TransactionType.TRANSFER, response.type());
    }

    @Test
    void aChosenTypeOnAManualTransactionWinsOverThePayeeRule() {
        BankAccount current = newAccount("current", "0");
        payeeTypeRuleRepository.save(new PayeeTypeRule("BARCLAYCARD", TransactionType.TRANSFER));

        TransactionResponse response = transactionService.addManualTransaction(new NewTransactionRequest(
                LocalDate.now(), current.getId(), new BigDecimal("-250"), null, "BARCLAYCARD", "", TransactionType.SPENDING));

        assertEquals(TransactionType.SPENDING, response.type());
    }

    @Test
    void aManualTransactionWithNoTypeOrRuleStoresNoTypeAndUsesTheDefault() {
        BankAccount current = newAccount("current", "0");

        TransactionResponse response = transactionService.addManualTransaction(new NewTransactionRequest(
                LocalDate.now(), current.getId(), new BigDecimal("50"), null, "FRIEND", "", null));

        assertEquals(TransactionType.INCOME, response.type());
        entityManager.flush();
        Object storedType = entityManager.createNativeQuery("SELECT type FROM transaction WHERE id = :id")
                .setParameter("id", response.id())
                .getSingleResult();
        assertNull(storedType);
    }
}
