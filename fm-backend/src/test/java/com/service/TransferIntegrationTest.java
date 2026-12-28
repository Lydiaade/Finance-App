package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.IsaKind;
import com.dto.FileUpload;
import com.dto.PayeeSegmentRule;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.request.NewMoveRequest;
import com.dto.request.NewTransactionRequest;
import com.dto.request.SetTransferAccountRequest;
import com.dto.request.TransferPairRequest;
import com.dto.request.UpdateTransactionSegmentRequest;
import com.dto.request.UpdateTransactionTypeRequest;
import com.dto.response.TransferSuggestionResponse;
import com.repository.AccountRepository;
import com.repository.FileUploadRepository;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.TransactionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({TransferService.class, TransactionService.class, SegmentService.class, BudgetService.class, DashboardService.class,
        SettingsService.class, IsaService.class, AccountService.class, FinanceManagerService.class})
class TransferIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2026, 3, 10);
    private static final YearMonth MARCH = YearMonth.of(2026, 3);

    @Autowired private TransferService transferService;
    @Autowired private TransactionService transactionService;
    @Autowired private SegmentService segmentService;
    @Autowired private DashboardService dashboardService;
    @Autowired private IsaService isaService;
    @Autowired private AccountService accountService;
    @Autowired private FinanceManagerService financeManagerService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private FileUploadRepository fileUploadRepository;
    @Autowired private PayeeSegmentRuleRepository payeeSegmentRuleRepository;
    @Autowired private EntityManager entityManager;

    private BankAccount everyday;
    private BankAccount savings;

    @BeforeEach
    void setUp() {
        segmentService.ensureStartingSegments();
        everyday = account("Everyday", BankAccountType.CURRENT, "1000.00");
        savings = account("Rainy day", BankAccountType.SAVINGS, "4000.00");
    }

    private BankAccount account(String name, BankAccountType type, String opening) {
        BankAccount account = new BankAccount(name, null, null, new BigDecimal(opening), LocalDate.of(2026, 1, 1));
        account.setAccountType(type);
        return accountRepository.save(account);
    }

    private BankAccount isa(String name, BankAccountType type, IsaKind kind) {
        BankAccount account = account(name, type, "0");
        account.setIsaKind(kind);
        return accountRepository.save(account);
    }

    private Transaction add(BankAccount account, LocalDate date, String amount, String payee) {
        return transactionRepository.save(new Transaction(date, account, new BigDecimal(amount), "Debit", payee, ""));
    }

    // Marks an account as having had a bank file imported.
    private void hasFiles(BankAccount account) {
        fileUploadRepository.save(new FileUpload(null, "statement.csv", 0, 0, DAY.atStartOfDay(), new ArrayList<>(), account));
    }

    private Transaction reload(Transaction transaction) {
        entityManager.flush();
        entityManager.clear();
        return transactionRepository.findById(transaction.getId()).orElse(null);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private BigDecimal saved() {
        return dashboardService.getMonth(MARCH).summary().saved();
    }

    private NewMoveRequest move(BankAccount from, BankAccount to, String amount) {
        return new NewMoveRequest(from.getId(), to.getId(), new BigDecimal(amount), DAY);
    }

    @Test
    void movingToSavingsChangesBothBalancesKeepsNetWorthAndSpendingAndIsSavedOnce() throws FileNotFoundException {
        add(everyday, DAY, "-40.00", "SHOP");
        BigDecimal netWorthBefore = accountService.getNetWorth().netWorth();
        BigDecimal spendingBefore = dashboardService.getMonth(MARCH).summary().spending();

        transferService.createMove(move(everyday, savings, "500"));

        assertMoney("460.00", financeManagerService.calculateAccountBalance(everyday));
        assertMoney("4500.00", financeManagerService.calculateAccountBalance(savings));
        assertMoney(netWorthBefore.toPlainString(), accountService.getNetWorth().netWorth());
        assertMoney(spendingBefore.toPlainString(), dashboardService.getMonth(MARCH).summary().spending());
        assertMoney("500.00", saved());
    }

    @Test
    void aMoveBothSidesKnowTheOtherAndHaveNoSegment() throws FileNotFoundException {
        transferService.createMove(move(everyday, savings, "500"));

        List<Transaction> sides = transactionRepository.findAll();
        assertEquals(2, sides.size());
        for (Transaction side : sides) {
            assertEquals(TransactionType.TRANSFER, side.getType());
            assertEquals("Undefined", side.getSegment());
            assertTrue(side.getLinkedTransaction() != null);
            assertFalse(side.isAddedByApp());
        }
        assertTrue(dashboardService.getMonth(MARCH).uncategorised().isEmpty());
    }

    @Test
    void aSideABankFileAlreadyBroughtInIsUsedInsteadOfAddingItAgain() throws FileNotFoundException {
        Transaction fromFile = add(everyday, DAY.minusDays(1), "-500.00", "RAINY DAY");

        transferService.createMove(move(everyday, savings, "500"));

        assertEquals(2, transactionRepository.findAll().size());
        assertEquals(savings.getId(), reload(fromFile).getTransferAccount().getId());
    }

    @Test
    void payingOffACardOrMovingBetweenSavingsIsNeitherSpendingNorSaving() throws FileNotFoundException {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, "-300.00");
        BankAccount isa = isa("Cash ISA", BankAccountType.SAVINGS, IsaKind.CASH);

        transferService.createMove(move(everyday, card, "300"));
        transferService.createMove(move(savings, isa, "1000"));

        assertMoney("0", saved());
        assertMoney("0", dashboardService.getMonth(MARCH).summary().spending());
        assertMoney("0.00", financeManagerService.calculateAccountBalance(card));
    }

    @Test
    void takingMoneyOutOfSavingsReducesSaved() throws FileNotFoundException {
        transferService.createMove(move(savings, everyday, "200"));

        assertMoney("-200.00", saved());
    }

    @Test
    void aMoveIntoAnIsaCountsTowardsTheAllowanceOnceBecauseOfTheAccount() throws FileNotFoundException {
        BankAccount isa = isa("Stocks and shares ISA", BankAccountType.INVESTMENTS, IsaKind.STOCKS_AND_SHARES);

        transferService.createMove(move(everyday, isa, "3000"));
        transferService.createMove(move(isa, isa("Other ISA", BankAccountType.SAVINGS, IsaKind.CASH), "500"));

        assertMoney("3000.00", isaService.getAllowance(2025).paidIn());
    }

    @Test
    void anAccountWithNoBankFileGetsItsSideAddedByTheApp() throws FileNotFoundException {
        Transaction payment = add(everyday, DAY, "-250.00", "VANGUARD");

        transferService.setTransferAccount(payment.getId(), new SetTransferAccountRequest(savings.getId(), false));

        Transaction side = reload(payment).getLinkedTransaction();
        assertEquals(savings.getId(), side.getAccount().getId());
        assertTrue(side.isAddedByApp());
        assertMoney("250.00", side.getAmount());
        assertMoney("250.00", saved());
    }

    @Test
    void anAccountWithFilesWaitsForItsSideAndLinksWhenItArrives() throws FileNotFoundException {
        hasFiles(savings);
        Transaction payment = add(everyday, DAY, "-250.00", "RAINY DAY");
        transferService.setTransferAccount(payment.getId(), new SetTransferAccountRequest(savings.getId(), false));
        assertNull(reload(payment).getLinkedTransaction());
        assertMoney("250.00", saved());

        Transaction arrived = add(savings, DAY.plusDays(2), "250.00", "FROM EVERYDAY");
        transferService.connectImported(List.of(arrived));

        assertEquals(arrived.getId(), reload(payment).getLinkedTransaction().getId());
        assertMoney("250.00", saved());
    }

    @Test
    void choosingASegmentForAMoveMakesItOrdinaryAndRemovesTheSideTheAppAdded() throws FileNotFoundException {
        Transaction payment = add(everyday, DAY, "-250.00", "VANGUARD");
        transferService.setTransferAccount(payment.getId(), new SetTransferAccountRequest(savings.getId(), false));

        transactionService.updateTransactionSegment(payment.getId(), new UpdateTransactionSegmentRequest("Shopping", false, false));

        Transaction ordinary = reload(payment);
        assertNull(ordinary.getTransferAccount());
        assertNull(ordinary.getLinkedTransaction());
        assertEquals(1, transactionRepository.findAll().size());
        assertMoney("0", saved());
    }

    @Test
    void deletingATypedInSideKeepsTheOtherWaitingForItsFile() throws FileNotFoundException {
        transferService.createMove(move(everyday, savings, "500"));
        Transaction out = transactionRepository.findAllByAccount_Id(everyday.getId()).get(0);
        int inId = transactionRepository.findAllByAccount_Id(savings.getId()).get(0).getId();

        transactionService.deleteTransaction(out.getId());

        entityManager.flush();
        entityManager.clear();
        Transaction in = transactionRepository.findById(inId).orElseThrow();
        assertNull(in.getLinkedTransaction());
        assertEquals(everyday.getId(), in.getTransferAccount().getId());
    }

    @Test
    void movesThatLookAlikeAreSuggestedButNeverLinkedWithoutAsking() throws FileNotFoundException {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, "0");
        Transaction out = add(everyday, DAY, "-278.45", "BARCLAYCARD");
        Transaction in = add(card, DAY.plusDays(1), "278.45", "PAYMENT RECEIVED");
        add(card, DAY.plusDays(10), "278.45", "TOO LATE");
        add(everyday, DAY, "278.45", "SAME ACCOUNT");

        List<TransferSuggestionResponse> suggestions = transferService.getSuggestions();

        assertEquals(1, suggestions.size());
        assertEquals(out.getId(), suggestions.get(0).out().id());
        assertEquals(in.getId(), suggestions.get(0).in().id());
        assertNull(reload(out).getTransferAccount());

        transferService.dismissPair(new TransferPairRequest(out.getId(), in.getId()));
        assertTrue(transferService.getSuggestions().isEmpty());
    }

    @Test
    void linkingASuggestionMakesBothSidesAMove() throws FileNotFoundException {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, "0");
        Transaction out = add(everyday, DAY, "-278.45", "BARCLAYCARD");
        Transaction in = add(card, DAY.plusDays(1), "278.45", "PAYMENT RECEIVED");

        transferService.linkPair(new TransferPairRequest(out.getId(), in.getId()));

        assertEquals(in.getId(), reload(out).getLinkedTransaction().getId());
        assertTrue(transferService.getSuggestions().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> transferService.linkPair(new TransferPairRequest(out.getId(), in.getId())));
    }

    @Test
    void onlyMoneyOutAndTheSameAmountInDifferentAccountsCanBeLinked() {
        Transaction out = add(everyday, DAY, "-100.00", "A");
        Transaction sameAccount = add(everyday, DAY, "100.00", "B");
        Transaction differentAmount = add(savings, DAY, "99.00", "C");

        assertThrows(IllegalArgumentException.class, () -> transferService.linkPair(new TransferPairRequest(out.getId(), sameAccount.getId())));
        assertThrows(IllegalArgumentException.class, () -> transferService.linkPair(new TransferPairRequest(out.getId(), differentAmount.getId())));
    }

    @Test
    void aMoveNeedsTwoAccountsAnAmountAndAPastDate() {
        assertThrows(IllegalArgumentException.class, () -> transferService.createMove(move(everyday, everyday, "10")));
        assertThrows(IllegalArgumentException.class, () -> transferService.createMove(move(everyday, savings, "0")));
        assertThrows(IllegalArgumentException.class, () -> transferService.createMove(
                new NewMoveRequest(everyday.getId(), savings.getId(), BigDecimal.TEN, LocalDate.now().plusDays(1))));
        assertThrows(FileNotFoundException.class, () -> transferService.createMove(
                new NewMoveRequest(everyday.getId(), 9999, BigDecimal.TEN, DAY)));
    }

    @Test
    void rememberingThePayeeMakesItsNextPaymentAMoveToo() throws FileNotFoundException {
        Transaction first = add(everyday, DAY, "-100.00", "RAINY DAY");
        transferService.setTransferAccount(first.getId(), new SetTransferAccountRequest(savings.getId(), true));

        PayeeSegmentRule rule = payeeSegmentRuleRepository.findByPaidTo("RAINY DAY").orElseThrow();
        assertEquals(savings.getId(), rule.getTransferAccount().getId());

        transactionService.addManualTransaction(new NewTransactionRequest(DAY.plusDays(7), everyday.getId(),
                new BigDecimal("-100"), null, "RAINY DAY", "", null));

        assertMoney("200.00", saved());
        assertEquals(4, transactionRepository.findAll().size());
    }

    @Test
    void deletingAnAccountTurnsMovesIntoItBackIntoOrdinaryTransactions() throws FileNotFoundException {
        hasFiles(savings);
        Transaction payment = add(everyday, DAY, "-250.00", "RAINY DAY");
        transferService.setTransferAccount(payment.getId(), new SetTransferAccountRequest(savings.getId(), true));

        accountService.deleteAccount(savings.getId());

        Transaction ordinary = reload(payment);
        assertNull(ordinary.getTransferAccount());
        assertTrue(payeeSegmentRuleRepository.findByPaidTo("RAINY DAY").isEmpty());
    }

    @Test
    void eachTransactionIsInOneSuggestionAtMost() {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, "0");
        BankAccount isa = isa("ISA", BankAccountType.SAVINGS, IsaKind.CASH);
        Transaction out = add(everyday, DAY, "-100.00", "MOVE");
        add(savings, DAY, "100.00", "IN ONE");
        add(card, DAY.plusDays(1), "100.00", "IN TWO");
        add(isa, DAY.plusDays(2), "100.00", "IN THREE");

        List<TransferSuggestionResponse> suggestions = transferService.getSuggestions();

        assertEquals(1, suggestions.size());
        assertEquals(out.getId(), suggestions.get(0).out().id());
    }

    @Test
    void twoSidesEachMarkedAsAMoveAreLinkedEvenAFewDaysApartAndCountOnce() throws FileNotFoundException {
        hasFiles(savings);
        Transaction out = add(everyday, LocalDate.of(2026, 3, 27), "-500.00", "RAINY DAY");
        Transaction in = add(savings, LocalDate.of(2026, 4, 1), "500.00", "FROM EVERYDAY");

        transferService.setTransferAccount(out.getId(), new SetTransferAccountRequest(savings.getId(), false));
        transferService.setTransferAccount(in.getId(), new SetTransferAccountRequest(everyday.getId(), false));

        assertEquals(in.getId(), reload(out).getLinkedTransaction().getId());
        BigDecimal savedOverBothMonths = saved().add(dashboardService.getMonth(YearMonth.of(2026, 4)).summary().saved());
        assertMoney("500.00", savedOverBothMonths);
    }

    @Test
    void twoUnlinkedMovesToEachOtherAreSuggestedSoTheyCanBeLinked() throws FileNotFoundException {
        hasFiles(savings);
        hasFiles(everyday);
        Transaction out = add(everyday, LocalDate.of(2026, 3, 1), "-500.00", "RAINY DAY");
        Transaction in = add(savings, LocalDate.of(2026, 3, 8), "500.00", "FROM EVERYDAY");
        transferService.setTransferAccount(out.getId(), new SetTransferAccountRequest(savings.getId(), false));
        entityManager.flush();
        in.setTransferAccount(everyday);
        in.setType(TransactionType.TRANSFER);
        transactionRepository.save(in);

        List<TransferSuggestionResponse> suggestions = transferService.getSuggestions();
        assertEquals(1, suggestions.size());
        transferService.linkPair(new TransferPairRequest(out.getId(), in.getId()));

        assertEquals(in.getId(), reload(out).getLinkedTransaction().getId());
    }

    @Test
    void aCardPaymentSentToTheWrongCardByItsPayeeRuleMovesToTheCardItMatches() throws FileNotFoundException {
        BankAccount goldCard = account("Gold card", BankAccountType.CREDIT_CARD, "0");
        BankAccount blueCard = account("Blue card", BankAccountType.CREDIT_CARD, "0");
        Transaction toGold = add(everyday, DAY.minusDays(20), "-80.00", "AMERICAN EXPRESS");
        transferService.setTransferAccount(toGold.getId(), new SetTransferAccountRequest(goldCard.getId(), true));
        Transaction toBlue = add(everyday, DAY, "-120.00", "AMERICAN EXPRESS");
        transferService.moveTo(toBlue, goldCard);
        assertMoney("200.00", financeManagerService.calculateAccountBalance(goldCard));

        Transaction received = add(blueCard, DAY.plusDays(2), "120.00", "PAYMENT RECEIVED - THANK YOU");
        assertEquals(1, transferService.linkClearMoves());

        assertEquals(received.getId(), reload(toBlue).getLinkedTransaction().getId());
        assertEquals(blueCard.getId(), reload(toBlue).getTransferAccount().getId());
        assertMoney("80.00", financeManagerService.calculateAccountBalance(goldCard));
        assertMoney("0", dashboardService.getMonth(MARCH).summary().spending());
        assertMoney("0", dashboardService.getMonth(MARCH).summary().otherIncome());
    }

    @Test
    void movesWithNothingButTheDateAndAmountInCommonAreLeftAsSuggestions() {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, "0");
        Transaction shop = add(everyday, DAY, "-20.00", "SHOP");
        add(card, DAY, "20.00", "REFUND");

        assertEquals(0, transferService.linkClearMoves());
        assertNull(reload(shop).getTransferAccount());
        assertEquals(1, transferService.getSuggestions().size());
    }

    @Test
    void aMoveYouSaidIsntOneIsNotLinkedAgain() throws FileNotFoundException {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, "0");
        Transaction out = add(everyday, DAY, "-120.00", "SOMEONE");
        add(card, DAY, "120.00", "PAYMENT RECEIVED - THANK YOU");
        assertEquals(1, transferService.linkClearMoves());

        transferService.setTransferAccount(out.getId(), new SetTransferAccountRequest(null, false));

        assertEquals(0, transferService.linkClearMoves());
        assertNull(reload(out).getTransferAccount());
        assertTrue(transferService.getSuggestions().isEmpty());
    }

    @Test
    void aTypeYouChoseIsNotUndoneByMatching() throws FileNotFoundException {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, "0");
        Transaction out = add(everyday, DAY, "-120.00", "SOMEONE");
        add(card, DAY, "120.00", "PAYMENT RECEIVED - THANK YOU");
        assertEquals(1, transferService.linkClearMoves());

        transactionService.updateTransactionType(out.getId(), new UpdateTransactionTypeRequest(TransactionType.SPENDING, false));

        assertEquals(0, transferService.linkClearMoves());
        assertEquals(TransactionType.SPENDING, reload(out).getType());
        assertNull(reload(out).getTransferAccount());
    }

    @Test
    void aPaymentGivenASavingsSegmentIsLeftAloneAndDoesntTakeOtherIncome() throws FileNotFoundException {
        Transaction pension = add(everyday, DAY, "-100.00", "VANGUARD PENSION");
        transactionService.updateTransactionSegment(pension.getId(), new UpdateTransactionSegmentRequest("Investments", false, false));
        Transaction fromMum = add(savings, DAY.plusDays(1), "100.00", "MUM");

        assertEquals(0, transferService.linkClearMoves());

        assertEquals("Investments", reload(pension).getSegment());
        assertNull(reload(fromMum).getTransferAccount());
    }

    @Test
    void aCardYouChoseYourselfIsNotOverriddenByAMatchOnAnotherCard() throws FileNotFoundException {
        BankAccount goldCard = account("Gold card", BankAccountType.CREDIT_CARD, "0");
        BankAccount blueCard = account("Blue card", BankAccountType.CREDIT_CARD, "0");
        Transaction payment = add(everyday, DAY, "-120.00", "AMERICAN EXPRESS");
        transferService.setTransferAccount(payment.getId(), new SetTransferAccountRequest(goldCard.getId(), true));
        add(blueCard, DAY.plusDays(2), "120.00", "PAYMENT RECEIVED - THANK YOU");

        assertEquals(0, transferService.linkClearMoves());

        assertEquals(goldCard.getId(), reload(payment).getTransferAccount().getId());
        assertMoney("120.00", financeManagerService.calculateAccountBalance(goldCard));
    }

    @Test
    void choosingASegmentAlsoCategorisesThePayeesOtherUncategorisedTransactions() throws FileNotFoundException {
        Transaction chosen = add(everyday, DAY, "-10.00", "TESCO");
        Transaction uncategorised = add(everyday, DAY.minusDays(40), "-15.00", "TESCO");
        Transaction alreadyChosen = add(everyday, DAY.minusDays(50), "-30.00", "TESCO");
        alreadyChosen.setSegment("Other");
        transactionRepository.save(alreadyChosen);

        transactionService.updateTransactionSegment(chosen.getId(), new UpdateTransactionSegmentRequest("Supermarket", false, true));

        assertEquals("Supermarket", reload(uncategorised).getSegment());
        assertEquals("Other", reload(alreadyChosen).getSegment());
    }

    @Test
    void givingASegmentToASideTheAppAddedMakesItAnOrdinaryTransaction() throws FileNotFoundException {
        Transaction payment = add(everyday, DAY, "-250.00", "VANGUARD");
        transferService.setTransferAccount(payment.getId(), new SetTransferAccountRequest(savings.getId(), false));
        Transaction appSide = reload(payment).getLinkedTransaction();

        transactionService.updateTransactionSegment(appSide.getId(), new UpdateTransactionSegmentRequest("Other income", false, false));

        Transaction ordinary = reload(appSide);
        assertFalse(ordinary.isAddedByApp());
        assertNull(ordinary.getTransferAccount());
        assertNull(reload(payment).getLinkedTransaction());
    }
}
