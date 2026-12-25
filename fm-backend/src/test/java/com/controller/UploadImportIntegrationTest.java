package com.controller;

import com.dto.BankAccount;
import com.jayway.jsonpath.JsonPath;
import com.dto.Transaction;
import com.repository.AccountRepository;
import com.repository.FileUploadRepository;
import com.repository.TransactionRepository;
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

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UploadImportIntegrationTest {

    private static final String HEADER = "Number,Date,Account,Amount,Subcategory,Memo\n";
    private static final String COFFEE = "0,01/04/2022,SORTNUMBER ACCNUMBER,-3.20,Debit,\"COFFEE SHOP\tON 01 APR\"\n";
    private static final String SALARY = "0,02/04/2022,SORTNUMBER ACCNUMBER,2000,Credit,\"EMPLOYER LTD\tPAY\"\n";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private FileUploadRepository fileUploadRepository;

    private BankAccount account;
    private long uploadsBefore;

    @BeforeEach
    void setUp() {
        uploadsBefore = fileUploadRepository.count();
        account = accountRepository.save(
                new BankAccount("Current Account", "SORTNUMBER", "ACCNUMBER", BigDecimal.ZERO, LocalDate.of(2022, 1, 1)));
    }

    private ResultActions upload(String content) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "statement.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
        return mockMvc.perform(multipart("/uploads/upload").file(file).param("bankAccount", String.valueOf(account.getId())));
    }

    private long accountTransactionCount() {
        return transactionRepository.findAllByAccount_Id(account.getId()).size();
    }

    @Test
    void importingTheSameFileTwiceAddsNothingTheSecondTime() throws Exception {
        upload(HEADER + COFFEE + SALARY)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.upload.successfulTransactions").value(2))
                .andExpect(jsonPath("$.duplicates", hasSize(0)));

        upload(HEADER + COFFEE + SALARY)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.upload.successfulTransactions").value(0))
                .andExpect(jsonPath("$.upload.failedTransactions").value(2))
                .andExpect(jsonPath("$.duplicates", hasSize(2)))
                .andExpect(jsonPath("$.duplicates[0].rowNumber").value(2))
                .andExpect(jsonPath("$.duplicates[0].paid_to").value("COFFEE SHOP"))
                .andExpect(jsonPath("$.duplicates[1].rowNumber").value(3));

        assertEquals(2, accountTransactionCount());
        assertEquals(2, fileUploadRepository.count() - uploadsBefore);
    }

    @Test
    void identicalRowsInOneFileAreBothSavedThenBothFlaggedOnReimport() throws Exception {
        upload(HEADER + COFFEE + COFFEE)
                .andExpect(jsonPath("$.upload.successfulTransactions").value(2));

        upload(HEADER + COFFEE + COFFEE)
                .andExpect(jsonPath("$.upload.successfulTransactions").value(0))
                .andExpect(jsonPath("$.duplicates", hasSize(2)));

        assertEquals(2, accountTransactionCount());
    }

    @Test
    void anOverlappingFileOnlySavesTheRowsNotAlreadyImported() throws Exception {
        upload(HEADER + COFFEE);

        upload(HEADER + COFFEE + COFFEE + SALARY)
                .andExpect(jsonPath("$.upload.successfulTransactions").value(2))
                .andExpect(jsonPath("$.duplicates", hasSize(1)))
                .andExpect(jsonPath("$.duplicates[0].rowNumber").value(2));

        assertEquals(3, accountTransactionCount());
    }

    @Test
    void aManuallyAddedTransactionCountsAsAlreadyImported() throws Exception {
        transactionRepository.save(new Transaction(LocalDate.of(2022, 4, 1), account, new BigDecimal("-3.20"),
                null, "COFFEE SHOP", "ON 01 APR"));

        upload(HEADER + COFFEE)
                .andExpect(jsonPath("$.upload.successfulTransactions").value(0))
                .andExpect(jsonPath("$.duplicates", hasSize(1)));
    }

    @Test
    void theSameTransactionOnAnotherAccountIsNotADuplicate() throws Exception {
        BankAccount other = accountRepository.save(
                new BankAccount("Other", "OTHERSORT", "OTHERACC", BigDecimal.ZERO, LocalDate.of(2022, 1, 1)));
        transactionRepository.save(new Transaction(LocalDate.of(2022, 4, 1), other, new BigDecimal("-3.20"),
                "Debit", "COFFEE SHOP", "ON 01 APR"));

        upload(HEADER + COFFEE)
                .andExpect(jsonPath("$.upload.successfulTransactions").value(1));
    }

    @Test
    void everyRowIsEitherSavedOrListed() throws Exception {
        upload(HEADER + COFFEE);

        upload(HEADER + COFFEE + SALARY + "0,99/99/2022,SORTNUMBER ACCNUMBER,-1,Debit,BAD\n")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.upload.successfulTransactions").value(1))
                .andExpect(jsonPath("$.upload.failedTransactions").value(2))
                .andExpect(jsonPath("$.duplicates", hasSize(1)))
                .andExpect(jsonPath("$.skippedRows", hasSize(1)))
                .andExpect(jsonPath("$.skippedRows[0].rowNumber").value(4))
                .andExpect(jsonPath("$.skippedRows[0].reason").value("Invalid date '99/99/2022', expected dd/mm/yyyy"));
    }

    @Test
    void importAnywaySavesTheDuplicateToTheUploadAndUpdatesItsCounts() throws Exception {
        upload(HEADER + COFFEE);
        String body = upload(HEADER + COFFEE).andReturn().getResponse().getContentAsString();
        long uploadId = ((Number) JsonPath.read(body, "$.upload.id")).longValue();

        mockMvc.perform(post("/uploads/upload/" + uploadId + "/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date": "2022-04-01", "amount": -3.20, "category": "Debit",
                                 "paid_to": "COFFEE SHOP", "memo": "ON 01 APR"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.successfulTransactions").value(1))
                .andExpect(jsonPath("$.failedTransactions").value(0));

        assertEquals(2, accountTransactionCount());
        assertEquals(1, fileUploadRepository.findById(uploadId).orElseThrow().getTransactions().size());
    }

    @Test
    void importAnywayRejectsARowWithoutAPayee() throws Exception {
        String body = upload(HEADER + COFFEE).andReturn().getResponse().getContentAsString();
        long uploadId = ((Number) JsonPath.read(body, "$.upload.id")).longValue();

        mockMvc.perform(post("/uploads/upload/" + uploadId + "/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\": \"2022-04-01\", \"amount\": -3.20}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Date, amount and payee are required"));
    }

    @Test
    void importAnywayReturns404ForAnUnknownUpload() throws Exception {
        mockMvc.perform(post("/uploads/upload/999999/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\": \"2022-04-01\", \"amount\": -3.20, \"paid_to\": \"COFFEE SHOP\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void aFileForAnotherAccountIsRejectedWithAMessageAndSavesNothing() throws Exception {
        upload(HEADER + COFFEE + "0,03/04/2022,SORTNUMBER 99999999,-1,Debit,ELSEWHERE\n")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string("Row 3 is for a different account than the one selected."));

        assertEquals(0, accountTransactionCount());
        assertEquals(0, fileUploadRepository.count() - uploadsBefore);
    }

    @Test
    void aFileInAnotherLayoutAsksForItsColumnsToBeMatched() throws Exception {
        upload("Date,Amount\n01/04/2022,-1\n")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.columns[0]").value("Date"))
                .andExpect(jsonPath("$.savedMatchFits").value(false));
        assertEquals(0, accountTransactionCount());
    }

    @Test
    void anUnknownAccountReturns404() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "statement.csv", "text/csv",
                (HEADER + COFFEE).getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/uploads/upload").file(file).param("bankAccount", "999999"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This bank account does not exist"));
    }
}
