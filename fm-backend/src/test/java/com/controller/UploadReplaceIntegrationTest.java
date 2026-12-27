package com.controller;

import com.dto.BankAccount;
import com.jayway.jsonpath.JsonPath;
import com.repository.AccountRepository;
import com.repository.FileUploadRepository;
import com.repository.TransactionRepository;
import com.service.AccountService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Fixing a past import's columns: the file replaces the import in one step. Not @Transactional, so a
// failed replace really rolls back, as it does in the app.
@SpringBootTest
@AutoConfigureMockMvc
class UploadReplaceIntegrationTest {

    private static final String HEADER = "Number,Date,Account,Amount,Subcategory,Memo\n";
    private static final String COFFEE = "0,01/04/2022,SORTNUMBER ACCNUMBER,-3.20,Debit,\"COFFEE SHOP\tON 01 APR\"\n";
    private static final String SALARY = "0,02/04/2022,SORTNUMBER ACCNUMBER,2000,Credit,\"EMPLOYER LTD\tPAY\"\n";
    private static final String OTHER_ACCOUNT_ROW = "0,03/04/2022,OTHERSORT OTHERNUMBER,-9.99,Debit,\"SHOP\tON 03 APR\"\n";

    @Autowired private MockMvc mockMvc;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private FileUploadRepository fileUploadRepository;
    @Autowired private AccountService accountService;

    private BankAccount account;
    private BankAccount otherAccount;

    @BeforeEach
    void setUp() {
        account = accountRepository.save(
                new BankAccount("Current Account", "SORTNUMBER", "ACCNUMBER", BigDecimal.ZERO, LocalDate.of(2022, 1, 1)));
        otherAccount = accountRepository.save(
                new BankAccount("Other Account", "OTHERSORT", "OTHERNUMBER", BigDecimal.ZERO, LocalDate.of(2022, 1, 1)));
    }

    @AfterEach
    void tearDown() {
        accountService.deleteAccount(account.getId());
        accountService.deleteAccount(otherAccount.getId());
    }

    private ResultActions upload(BankAccount into, String content, Long replaces) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "statement.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
        var request = multipart("/uploads/upload").file(file).param("bankAccount", String.valueOf(into.getId()));
        if (replaces != null) {
            request.param("replaces", String.valueOf(replaces));
        }
        return mockMvc.perform(request);
    }

    private long importOf(BankAccount into, String content) throws Exception {
        String body = upload(into, content, null).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.upload.id")).longValue();
    }

    private int transactionCount(BankAccount of) {
        return transactionRepository.findAllByAccount_Id(of.getId()).size();
    }

    @Test
    void theFileTakesThePlaceOfThePastImportWithoutItsRowsCountingAsDuplicates() throws Exception {
        long past = importOf(account, HEADER + COFFEE);

        upload(account, HEADER + COFFEE + SALARY, past)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.upload.successfulTransactions").value(2))
                .andExpect(jsonPath("$.duplicates").isEmpty());

        assertTrue(fileUploadRepository.findById(past).isEmpty());
        assertEquals(2, transactionCount(account));
    }

    @Test
    void aReplaceThatFailsLeavesThePastImportAsItWas() throws Exception {
        long past = importOf(account, HEADER + COFFEE + SALARY);

        upload(account, HEADER + COFFEE + OTHER_ACCOUNT_ROW, past).andExpect(status().isUnprocessableEntity());

        assertTrue(fileUploadRepository.findById(past).isPresent());
        assertEquals(2, transactionCount(account));
    }

    @Test
    void anUnreadableFileLeavesThePastImportAsItWas() throws Exception {
        long past = importOf(account, HEADER + COFFEE);

        upload(account, HEADER, past).andExpect(status().isBadRequest());

        assertTrue(fileUploadRepository.findById(past).isPresent());
        assertEquals(1, transactionCount(account));
    }

    @Test
    void aPastImportOfAnotherAccountCantBeReplaced() throws Exception {
        long othersImport = importOf(otherAccount, HEADER + OTHER_ACCOUNT_ROW);

        upload(account, HEADER + COFFEE, othersImport).andExpect(status().isUnprocessableEntity());

        assertTrue(fileUploadRepository.findById(othersImport).isPresent());
        assertEquals(1, transactionCount(otherAccount));
        assertEquals(0, transactionCount(account));
    }
}
