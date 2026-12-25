package com.controller;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.PayeeSegmentRule;
import com.dto.Transaction;
import com.jayway.jsonpath.JsonPath;
import com.repository.AccountRepository;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.TransactionRepository;
import com.service.AccountService;
import com.service.DashboardService;
import com.service.SegmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// "Done when": moving £500 from Everyday to Savings changes both balances, leaves net worth and
// spending the same, and counts as saved once, whether you import one file or both.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MoveImportIntegrationTest {

    private static final String HEADER = "Number,Date,Account,Amount,Subcategory,Memo\n";
    private static final YearMonth MARCH = YearMonth.of(2026, 3);

    @Autowired private MockMvc mockMvc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private PayeeSegmentRuleRepository payeeSegmentRuleRepository;
    @Autowired private DashboardService dashboardService;
    @Autowired private AccountService accountService;
    @Autowired private SegmentService segmentService;

    private BankAccount everyday;
    private BankAccount savings;

    @BeforeEach
    void setUp() {
        segmentService.ensureStartingSegments();
        everyday = account("Everyday", BankAccountType.CURRENT, "11-11-11", "11111111");
        savings = account("Rainy day", BankAccountType.SAVINGS, "22-22-22", "22222222");
    }

    private BankAccount account(String name, BankAccountType type, String sortCode, String number) {
        BankAccount account = new BankAccount(name, sortCode, number, new BigDecimal("1000.00"), LocalDate.of(2026, 1, 1));
        account.setAccountType(type);
        return accountRepository.save(account);
    }

    private String row(BankAccount account, String date, String amount, String payee) {
        return "0," + date + "," + account.getSortCode() + " " + account.getAccountNumber() + "," + amount + ",Debit,\"" + payee + "\tREF\"\n";
    }

    private ResultActions upload(BankAccount account, String rows) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "statement.csv", "text/csv", (HEADER + rows).getBytes(StandardCharsets.UTF_8));
        return mockMvc.perform(multipart("/uploads/upload").file(file).param("bankAccount", String.valueOf(account.getId())));
    }

    private BigDecimal saved() {
        return dashboardService.getMonth(MARCH).summary().saved();
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private void assertDoneWhen(BigDecimal netWorthBefore) throws Exception {
        assertMoney("500.00", saved());
        assertMoney("0", dashboardService.getMonth(MARCH).summary().spending());
        assertMoney(netWorthBefore.toPlainString(), accountService.getNetWorth().netWorth());
        assertMoney("500.00", accountService.getAccountBalance(everyday.getId()).currentBalance());
        assertMoney("1500.00", accountService.getAccountBalance(savings.getId()).currentBalance());
    }

    @Test
    void oneFileWithAPayeeRuleAddsTheSavingsSideForYou() throws Exception {
        PayeeSegmentRule rule = new PayeeSegmentRule("RAINY DAY", "Undefined");
        rule.setTransferAccount(savings);
        payeeSegmentRuleRepository.save(rule);
        BigDecimal netWorthBefore = accountService.getNetWorth().netWorth();

        upload(everyday, row(everyday, "10/03/2026", "-500", "RAINY DAY")).andExpect(status().isAccepted());

        assertEquals(1, transactionRepository.findAllByAccount_Id(savings.getId()).size());
        assertTrue(transactionRepository.findAllByAccount_Id(savings.getId()).get(0).isAddedByApp());
        assertDoneWhen(netWorthBefore);
    }

    @Test
    void bothFilesLinkedFromTheSuggestionCountOnce() throws Exception {
        BigDecimal netWorthBefore = accountService.getNetWorth().netWorth();
        upload(everyday, row(everyday, "10/03/2026", "-500", "RAINY DAY")).andExpect(status().isAccepted());
        upload(savings, row(savings, "11/03/2026", "500", "FROM EVERYDAY")).andExpect(status().isAccepted());

        String suggestions = mockMvc.perform(get("/transactions/moves/suggestions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        int outId = JsonPath.read(suggestions, "$[0].out.id");
        int inId = JsonPath.read(suggestions, "$[0].in.id");
        mockMvc.perform(post("/transactions/moves/link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outTransactionId\": " + outId + ", \"inTransactionId\": " + inId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transferAccountName").value("Rainy day"))
                .andExpect(jsonPath("$.linked").value(true));

        assertDoneWhen(netWorthBefore);
    }

    @Test
    void aMoveTypedInIsMatchedWhenTheFilesBringItInRatherThanAddedTwice() throws Exception {
        BigDecimal netWorthBefore = accountService.getNetWorth().netWorth();
        mockMvc.perform(post("/transactions/move").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\": " + everyday.getId() + ", \"toAccountId\": " + savings.getId()
                                + ", \"amount\": 500, \"date\": \"2026-03-10\"}"))
                .andExpect(status().isCreated());

        upload(everyday, row(everyday, "11/03/2026", "-500", "RAINY DAY"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.upload.successfulTransactions").value(0))
                .andExpect(jsonPath("$.duplicates.length()").value(1));
        upload(savings, row(savings, "12/03/2026", "500", "FROM EVERYDAY")).andExpect(status().isAccepted());

        assertEquals(2, transactionRepository.findAll().stream()
                .filter(t -> t.getAccount().getId() == everyday.getId() || t.getAccount().getId() == savings.getId()).count());
        assertDoneWhen(netWorthBefore);
    }

    @Test
    void undoingAnImportRemovesTheSideTheAppAddedAndKeepsATypedInOne() throws Exception {
        PayeeSegmentRule rule = new PayeeSegmentRule("RAINY DAY", "Undefined");
        rule.setTransferAccount(savings);
        payeeSegmentRuleRepository.save(rule);
        String result = upload(everyday, row(everyday, "10/03/2026", "-500", "RAINY DAY"))
                .andReturn().getResponse().getContentAsString();
        Integer uploadId = JsonPath.read(result, "$.upload.id");

        mockMvc.perform(delete("/uploads/upload/" + uploadId)).andExpect(status().isNoContent());

        assertTrue(transactionRepository.findAllByAccount_Id(savings.getId()).isEmpty());
        assertTrue(transactionRepository.findAllByAccount_Id(everyday.getId()).isEmpty());
        assertMoney("0", saved());
    }

    @Test
    void aMovesSideImportedLaterIntoAnAccountWithFilesIsLinkedToIt() throws Exception {
        upload(savings, row(savings, "01/03/2026", "1", "INTEREST")).andExpect(status().isAccepted());
        PayeeSegmentRule rule = new PayeeSegmentRule("RAINY DAY", "Undefined");
        rule.setTransferAccount(savings);
        payeeSegmentRuleRepository.save(rule);

        upload(everyday, row(everyday, "10/03/2026", "-500", "RAINY DAY")).andExpect(status().isAccepted());
        assertEquals(1, transactionRepository.findAllByAccount_Id(savings.getId()).size());
        upload(savings, row(savings, "11/03/2026", "500", "FROM EVERYDAY")).andExpect(status().isAccepted());

        Transaction out = transactionRepository.findAllByAccount_Id(everyday.getId()).get(0);
        assertEquals(savings.getId(), out.getLinkedTransaction().getAccount().getId());
        assertMoney("500.00", saved());
    }

    @Test
    void aTypedInMoveMatchesItsNearestRowSoAnotherPaymentOfTheSameAmountIsStillAdded() throws Exception {
        mockMvc.perform(post("/transactions/move").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fromAccountId\": " + everyday.getId() + ", \"toAccountId\": " + savings.getId()
                        + ", \"amount\": 100, \"date\": \"2026-03-10\"}"));

        upload(everyday, row(everyday, "09/03/2026", "-100", "PLUMBER") + row(everyday, "10/03/2026", "-100", "RAINY DAY"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.upload.successfulTransactions").value(1))
                .andExpect(jsonPath("$.duplicates[0].paid_to").value("RAINY DAY"))
                .andExpect(jsonPath("$.duplicates[0].reason").value("Matches a move between your accounts you added"));

        assertTrue(transactionRepository.findAllByAccount_Id(everyday.getId()).stream().anyMatch(t -> "PLUMBER".equals(t.getPaid_to())));
    }

    @Test
    void addingAnywayAPaymentAPayeeRuleMakesAMoveAddsItsOtherSide() throws Exception {
        PayeeSegmentRule rule = new PayeeSegmentRule("RAINY DAY", "Undefined");
        rule.setTransferAccount(savings);
        payeeSegmentRuleRepository.save(rule);
        upload(everyday, row(everyday, "10/03/2026", "-500", "RAINY DAY"));
        String second = upload(everyday, row(everyday, "10/03/2026", "-500", "RAINY DAY")).andReturn().getResponse().getContentAsString();
        Integer uploadId = JsonPath.read(second, "$.upload.id");

        mockMvc.perform(post("/uploads/upload/" + uploadId + "/transactions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\": \"2026-03-10\", \"amount\": -500, \"category\": \"Debit\", \"paid_to\": \"RAINY DAY\", \"memo\": \"REF\"}"))
                .andExpect(status().isCreated());

        assertEquals(2, transactionRepository.findAllByAccount_Id(savings.getId()).size());
        assertMoney("1000.00", saved());
    }
}
