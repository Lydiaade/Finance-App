package com.controller;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.ColumnMatch;
import com.dto.ImportPreset;
import com.dto.Transaction;
import com.repository.AccountRepository;
import com.repository.ColumnMatchRepository;
import com.repository.TransactionRepository;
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
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ColumnMatchImportIntegrationTest {

    // A card file in the common layout: purchases positive, refunds and payments negative.
    private static final String CARD_FILE = "Date,Description,Card Member,Amount\n"
            + "18/12/2026,PRET A MANGER,L SMITH,6.45\n"
            + "19/12/2026,\"BOOTS, OXFORD ST\",L SMITH,\"1,012.30\"\n"
            + "20/12/2026,PAYMENT RECEIVED - THANK YOU,L SMITH,-500.00\n";

    // A bank file with separate money in and money out columns and its own account number column.
    private static final String HALIFAX_FILE = "Transaction Date,Transaction Type,Sort Code,Account Number,Transaction Description,Debit Amount,Credit Amount,Balance\n"
            + "18/12/2026,DEB,'11-22-33,12345678,TESCO STORES,42.18,,957.82\n"
            + "19/12/2026,FPI,'11-22-33,12345678,EMPLOYER LTD,,2500.00,3457.82\n";

    private static final String BARCLAYS_FILE = "Number,Date,Account,Amount,Subcategory,Memo\n"
            + "0,01/04/2022,11-22-33 12345678,-3.20,Debit,\"COFFEE SHOP\tON 01 APR\"\n";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private ColumnMatchRepository columnMatchRepository;

    private BankAccount account(String name, BankAccountType type, String sortCode, String accountNumber) {
        BankAccount account = new BankAccount(name, sortCode, accountNumber, BigDecimal.ZERO, LocalDate.of(2020, 1, 1));
        account.setAccountType(type);
        return accountRepository.save(account);
    }

    private ResultActions upload(BankAccount account, String content) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "statement.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
        return mockMvc.perform(multipart("/uploads/upload").file(file).param("bankAccount", String.valueOf(account.getId())));
    }

    private ResultActions saveMatch(BankAccount account, String json) throws Exception {
        return mockMvc.perform(put("/accounts/account/" + account.getId() + "/column-match")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private List<Transaction> transactions(BankAccount account) {
        return transactionRepository.findAllByAccount_Id(account.getId()).stream()
                .sorted(Comparator.comparing(Transaction::getDate)).toList();
    }

    @Test
    void aCardFileAsksForItsColumnsWithAGoodGuessToStartFrom() throws Exception {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, null, null);

        upload(card, CARD_FILE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.columns.length()").value(4))
                .andExpect(jsonPath("$.examples['Card Member']").value("L SMITH"))
                .andExpect(jsonPath("$.suggestedMatch.dateColumn").value("Date"))
                .andExpect(jsonPath("$.suggestedMatch.payeeColumn").value("Description"))
                .andExpect(jsonPath("$.suggestedMatch.amountColumn").value("Amount"))
                .andExpect(jsonPath("$.suggestedMatch.dateFormat").value("DAY_MONTH_YEAR"))
                .andExpect(jsonPath("$.suggestedMatch.purchasesPositive").value(true))
                .andExpect(jsonPath("$.savedMatchFits").value(false));
        assertTrue(transactions(card).isEmpty());
    }

    @Test
    void fullMonthNamesAndTimesWithAZoneAreGuessed() throws Exception {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, null, null);

        upload(card, "Date,Description,Amount\n27 February 2026,PRET,6.45\n")
                .andExpect(jsonPath("$.suggestedMatch.dateFormat").value("DAY_MONTH_NAME_YEAR"));
        upload(card, "Date,Description,Amount\n2026-07-28 20:39:32+00:00,PRET,6.45\n")
                .andExpect(jsonPath("$.suggestedMatch.dateFormat").value("YEAR_MONTH_DAY"));
    }

    @Test
    void onceMatchedACardFileImportsWithPurchasesCountedAsSpending() throws Exception {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, null, null);
        saveMatch(card, "{\"dateColumn\": \"Date\", \"payeeColumn\": \"Description\", \"amountColumn\": \"Amount\", "
                + "\"dateFormat\": \"DAY_MONTH_YEAR\", \"purchasesPositive\": true}")
                .andExpect(status().isOk());

        upload(card, CARD_FILE).andExpect(status().isAccepted());

        List<Transaction> imported = transactions(card);
        assertEquals(List.of("-6.45", "-1012.30", "500.00"), imported.stream().map(t -> t.getAmount().toPlainString()).toList());
        assertEquals("BOOTS, OXFORD ST", imported.get(1).getPaid_to());
        assertEquals("SPENDING", imported.get(0).getType().name());
        assertEquals("INCOME", imported.get(2).getType().name());
    }

    @Test
    void separateMoneyInAndOutColumnsBecomeOneSignedAmountAndTheAccountNumberIsChecked() throws Exception {
        BankAccount halifax = account("Halifax", BankAccountType.CURRENT, null, "12345678");
        saveMatch(halifax, "{\"dateColumn\": \"Transaction Date\", \"payeeColumn\": \"Transaction Description\", "
                + "\"moneyInColumn\": \"Credit Amount\", \"moneyOutColumn\": \"Debit Amount\", \"accountColumn\": \"Account Number\", "
                + "\"categoryColumn\": \"Transaction Type\", \"dateFormat\": \"DAY_MONTH_YEAR\"}")
                .andExpect(status().isOk());

        upload(halifax, HALIFAX_FILE).andExpect(status().isAccepted());

        List<Transaction> imported = transactions(halifax);
        assertEquals(List.of("-42.18", "2500.00"), imported.stream().map(t -> t.getAmount().toPlainString()).toList());
        assertEquals("DEB", imported.get(0).getCategory());

        BankAccount other = account("Other", BankAccountType.CURRENT, null, "87654321");
        saveMatch(other, "{\"dateColumn\": \"Transaction Date\", \"payeeColumn\": \"Transaction Description\", "
                + "\"moneyInColumn\": \"Credit Amount\", \"moneyOutColumn\": \"Debit Amount\", \"accountColumn\": \"Account Number\", "
                + "\"dateFormat\": \"DAY_MONTH_YEAR\"}");
        upload(other, HALIFAX_FILE)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string("Row 2 is for a different account than the one selected."));
    }

    @Test
    void anAccountWithNoAccountNumberIsntChecked() throws Exception {
        BankAccount halifax = account("Halifax", BankAccountType.CURRENT, null, null);
        saveMatch(halifax, "{\"dateColumn\": \"Transaction Date\", \"payeeColumn\": \"Transaction Description\", "
                + "\"moneyInColumn\": \"Credit Amount\", \"moneyOutColumn\": \"Debit Amount\", \"accountColumn\": \"Account Number\", "
                + "\"dateFormat\": \"DAY_MONTH_YEAR\"}");

        upload(halifax, HALIFAX_FILE).andExpect(status().isAccepted());

        assertEquals(2, transactions(halifax).size());
    }

    @Test
    void aBarclaysFileGivesAnAccountWithNoMatchTheBarclaysLayout() throws Exception {
        BankAccount barclays = account("Everyday", BankAccountType.CURRENT, "11-22-33", "12345678");

        upload(barclays, BARCLAYS_FILE).andExpect(status().isAccepted());

        ColumnMatch saved = columnMatchRepository.findByAccount_Id(barclays.getId()).orElseThrow();
        assertEquals(ImportPreset.BARCLAYS, saved.getPreset());
        Transaction coffee = transactions(barclays).get(0);
        assertEquals("COFFEE SHOP", coffee.getPaid_to());
        assertEquals("ON 01 APR", coffee.getMemo());
    }

    @Test
    void aFileMissingTheSavedMatchsColumnsAsksAgainStartingFromAGuess() throws Exception {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, null, null);
        upload(card, BARCLAYS_FILE).andExpect(status().isAccepted());

        upload(card, CARD_FILE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.savedMatchFits").value(false))
                .andExpect(jsonPath("$.suggestedMatch.payeeColumn").value("Description"));
    }

    @Test
    void theLayoutOfAFileCanBeCheckedWithoutImportingIt() throws Exception {
        BankAccount barclays = account("Everyday", BankAccountType.CURRENT, "11-22-33", "12345678");
        upload(barclays, BARCLAYS_FILE);
        MockMultipartFile file = new MockMultipartFile("file", "statement.csv", "text/csv", BARCLAYS_FILE.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/uploads/layout").file(file).param("bankAccount", String.valueOf(barclays.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savedMatchFits").value(true))
                .andExpect(jsonPath("$.suggestedMatch.preset").value("BARCLAYS"));
        assertEquals(1, transactions(barclays).size());
    }

    @Test
    void aMatchNeedsADatePayeeAndOneKindOfAmount() throws Exception {
        BankAccount card = account("Card", BankAccountType.CREDIT_CARD, null, null);

        saveMatch(card, "{\"payeeColumn\": \"Description\", \"amountColumn\": \"Amount\", \"dateFormat\": \"DAY_MONTH_YEAR\"}")
                .andExpect(status().isBadRequest()).andExpect(content().string("Choose the date column"));
        saveMatch(card, "{\"dateColumn\": \"Date\", \"payeeColumn\": \"Description\", \"dateFormat\": \"DAY_MONTH_YEAR\"}")
                .andExpect(status().isBadRequest()).andExpect(content().string("Choose an amount column, or money in and money out columns"));
        saveMatch(card, "{\"dateColumn\": \"Date\", \"payeeColumn\": \"Description\", \"amountColumn\": \"Amount\", \"moneyInColumn\": \"In\", \"dateFormat\": \"DAY_MONTH_YEAR\"}")
                .andExpect(status().isBadRequest());
        saveMatch(card, "{\"dateColumn\": \"Date\", \"payeeColumn\": \"Date\", \"amountColumn\": \"Amount\", \"dateFormat\": \"DAY_MONTH_YEAR\"}")
                .andExpect(status().isBadRequest()).andExpect(content().string("'Date' is chosen for two things"));
        saveMatch(card, "{\"dateColumn\": \"Date\", \"payeeColumn\": \"Description\", \"amountColumn\": \"Amount\"}")
                .andExpect(status().isBadRequest()).andExpect(content().string("Choose how dates are written"));
    }

    @Test
    void savingTheBarclaysPresetBackKeepsItsRules() throws Exception {
        BankAccount barclays = account("Everyday", BankAccountType.CURRENT, "11-22-33", "12345678");

        saveMatch(barclays, "{\"preset\": \"BARCLAYS\"}").andExpect(status().isOk());
        upload(barclays, BARCLAYS_FILE).andExpect(status().isAccepted());

        assertEquals(ImportPreset.BARCLAYS, columnMatchRepository.findByAccount_Id(barclays.getId()).orElseThrow().getPreset());
        assertEquals("ON 01 APR", transactions(barclays).get(0).getMemo());
    }

    @Test
    void anotherBanksFileWithBarclaysColumnNamesIsntTreatedAsBarclays() throws Exception {
        BankAccount account = account("Other bank", BankAccountType.CURRENT, null, null);

        upload(account, "Date,Account,Amount,Memo\n01/04/2022,12345678,-3.20,COFFEE SHOP\n")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.suggestedMatch.preset").doesNotExist());
        assertTrue(columnMatchRepository.findByAccount_Id(account.getId()).isEmpty());
    }

    @Test
    void aBarclaysFileThatFailsToImportSavesNoMatch() throws Exception {
        BankAccount barclays = account("Everyday", BankAccountType.CURRENT, "99-99-99", "99999999");

        upload(barclays, BARCLAYS_FILE).andExpect(status().isUnprocessableEntity());

        assertTrue(columnMatchRepository.findByAccount_Id(barclays.getId()).isEmpty());
        assertTrue(transactions(barclays).isEmpty());
    }
}
