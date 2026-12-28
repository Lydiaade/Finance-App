package com.controller;

import com.dto.AccountBalance;
import com.dto.BankAccount;
import com.dto.request.RecordBalanceRequest;
import com.dto.response.NetWorthResponse;
import com.dto.ColumnMatch;
import com.dto.request.ColumnMatchRequest;
import com.dto.BankAccountType;
import com.dto.request.UpdateAccountRequest;
import com.dto.response.AccountMonthResponse;
import com.dto.response.AccountSummaryResponse;
import com.dto.Transaction;
import com.dto.response.AccountBalanceResponse;
import com.service.AccountService;
import com.service.ColumnMatchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// FM-52: HTTP-level coverage for GET /accounts/account/{id}/transactions - complements the
// Mockito-based AccountServiceTest (business rules) by proving the controller actually parses the
// ISO "yyyy-MM-dd" query params into real LocalDates before calling the service (AC-1), leaves the
// existing page/size params and success response shape alone when no dates are supplied (AC-2),
// and translates the service's validation IllegalArgumentException into a real 400 with the
// exception's message as a plain-text body (AC-3/AC-4/AC-5), matching TransactionController's
// existing addTransaction/updateTransactionSegment pattern.
// FM-53: extended to also cover the new `segment` query param (AC-13) - absent, blank, and
// present, alone and combined with the existing date params - proving the controller passes it
// straight through to the service without altering the response shape.
@WebMvcTest(AccountController.class)
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AccountService accountService;

    @MockBean
    private ColumnMatchService columnMatchService;

    // AC-2: no startDate/endDate/segment supplied -> service is called with null dates and null
    // segment, same page/size handling as before, 200 with the page body.
    @Test
    void noFilterParamsSuppliedCallsServiceWithNullsAndReturns200() throws Exception {
        Page<Transaction> stubbedPage = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
        when(accountService.getPaginatedAccountTransactions(eq(1), eq(0), eq(10), isNull(), isNull(), isNull()))
                .thenReturn(stubbedPage);

        mockMvc.perform(get("/accounts/account/1/transactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        verify(accountService).getPaginatedAccountTransactions(1, 0, 10, null, null, null);
    }

    // AC-1: startDate/endDate query params (ISO yyyy-MM-dd) are parsed into real LocalDates and
    // passed through to the service.
    @Test
    void dateParamsAreParsedFromIsoStringsAndPassedToTheService() throws Exception {
        Page<Transaction> stubbedPage = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
        when(accountService.getPaginatedAccountTransactions(
                eq(1), eq(0), eq(10), eq(LocalDate.of(2024, 1, 1)), eq(LocalDate.of(2024, 1, 31)), isNull()))
                .thenReturn(stubbedPage);

        mockMvc.perform(get("/accounts/account/1/transactions")
                        .param("startDate", "2024-01-01")
                        .param("endDate", "2024-01-31"))
                .andExpect(status().isOk());

        verify(accountService).getPaginatedAccountTransactions(
                1, 0, 10, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 31), null);
    }

    // AC-5/AC-13: a segment param, on its own (no dates), is parsed and passed straight through.
    @Test
    void segmentParamAloneIsPassedThroughToTheService() throws Exception {
        Page<Transaction> stubbedPage = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
        when(accountService.getPaginatedAccountTransactions(eq(1), eq(0), eq(10), isNull(), isNull(), eq("Groceries")))
                .thenReturn(stubbedPage);

        mockMvc.perform(get("/accounts/account/1/transactions")
                        .param("segment", "Groceries"))
                .andExpect(status().isOk());

        verify(accountService).getPaginatedAccountTransactions(1, 0, 10, null, null, "Groceries");
    }

    // AC-8: segment and date-range params combine on the same request - both are threaded through
    // to the same service call, no alternate request shape.
    @Test
    void segmentAndDateParamsCombineOnTheSameRequest() throws Exception {
        Page<Transaction> stubbedPage = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
        when(accountService.getPaginatedAccountTransactions(
                eq(1), eq(0), eq(10), eq(LocalDate.of(2024, 1, 1)), eq(LocalDate.of(2024, 1, 31)), eq("Bills")))
                .thenReturn(stubbedPage);

        mockMvc.perform(get("/accounts/account/1/transactions")
                        .param("startDate", "2024-01-01")
                        .param("endDate", "2024-01-31")
                        .param("segment", "Bills"))
                .andExpect(status().isOk());

        verify(accountService).getPaginatedAccountTransactions(
                1, 0, 10, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 31), "Bills");
    }

    // AC-7: a blank/whitespace-only segment param is still passed through as-is (the
    // no-filter-if-blank decision lives in the service/specification layer, not the controller) -
    // this just proves the controller doesn't reject or otherwise mangle it.
    @Test
    void blankSegmentParamIsPassedThroughUnmodified() throws Exception {
        Page<Transaction> stubbedPage = new PageImpl<>(List.of(), PageRequest.of(0, 10), 0);
        when(accountService.getPaginatedAccountTransactions(eq(1), eq(0), eq(10), isNull(), isNull(), eq("   ")))
                .thenReturn(stubbedPage);

        mockMvc.perform(get("/accounts/account/1/transactions")
                        .param("segment", "   "))
                .andExpect(status().isOk());

        verify(accountService).getPaginatedAccountTransactions(1, 0, 10, null, null, "   ");
    }

    // AC-3: service rejection for a lone date param must surface as a real 400 with the
    // exception's message as the body.
    @Test
    void serviceRejectionForALoneDateParamReturns400WithMessageBody() throws Exception {
        when(accountService.getPaginatedAccountTransactions(eq(1), eq(0), eq(10), eq(LocalDate.of(2024, 1, 1)), isNull(), isNull()))
                .thenThrow(new IllegalArgumentException("Both start date and end date are required"));

        mockMvc.perform(get("/accounts/account/1/transactions")
                        .param("startDate", "2024-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Both start date and end date are required"));
    }

    // AC-4: an inverted range surfaces the service's specific message via 400.
    @Test
    void serviceRejectionForAnInvertedRangeReturns400WithMessageBody() throws Exception {
        when(accountService.getPaginatedAccountTransactions(
                eq(1), eq(0), eq(10), eq(LocalDate.of(2024, 1, 31)), eq(LocalDate.of(2024, 1, 1)), isNull()))
                .thenThrow(new IllegalArgumentException("Start date cannot be after end date"));

        mockMvc.perform(get("/accounts/account/1/transactions")
                        .param("startDate", "2024-01-31")
                        .param("endDate", "2024-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Start date cannot be after end date"));
    }

    // AC-5: a future date surfaces the service's specific message via 400.
    @Test
    void serviceRejectionForAFutureDateReturns400WithMessageBody() throws Exception {
        LocalDate future = LocalDate.now().plusDays(1);
        when(accountService.getPaginatedAccountTransactions(eq(1), eq(0), eq(10), eq(future), eq(future), isNull()))
                .thenThrow(new IllegalArgumentException("Date cannot be in the future"));

        mockMvc.perform(get("/accounts/account/1/transactions")
                        .param("startDate", future.toString())
                        .param("endDate", future.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Date cannot be in the future"));
    }

    // AC-9: date validation still fires (and still surfaces as 400) even when a segment param is
    // also present - segment must not short-circuit the existing date validation.
    @Test
    void dateValidationStillAppliesWhenASegmentParamIsAlsoPresent() throws Exception {
        when(accountService.getPaginatedAccountTransactions(eq(1), eq(0), eq(10), eq(LocalDate.of(2024, 1, 1)), isNull(), eq("Groceries")))
                .thenThrow(new IllegalArgumentException("Both start date and end date are required"));

        mockMvc.perform(get("/accounts/account/1/transactions")
                        .param("startDate", "2024-01-01")
                        .param("segment", "Groceries"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Both start date and end date are required"));
    }

    // A successful delete (including of an account that had FileUpload rows, per FM-63) must
    // return a genuine 2xx - the frontend only navigates away on a successful response.
    @Test
    void deleteAccountReturnsNoContentOnSuccess() throws Exception {
        doNothing().when(accountService).deleteAccount(1);

        mockMvc.perform(delete("/accounts/account/1"))
                .andExpect(status().isNoContent());

        verify(accountService).deleteAccount(1);
    }

    // FM-63 leaves this contract untouched: any exception raised by the service (e.g. the
    // account not existing) still surfaces as a 404, not a new error shape.
    @Test
    void deleteAccountForNonExistentIdStillReturns404() throws Exception {
        doThrow(new org.springframework.dao.EmptyResultDataAccessException(1))
                .when(accountService).deleteAccount(999);

        mockMvc.perform(delete("/accounts/account/999"))
                .andExpect(status().isNotFound());
    }

    // ---- PATCH /accounts/account/{id}/balance ----

    @Test
    void updateAccountBalanceReturns200WithUpdatedAccount() throws Exception {
        BankAccount updated = new BankAccount("Account Name", "SORT NUMBER", "ACCOUNT NUMBER",
                new BigDecimal("123.45"), LocalDate.of(2024, 6, 1));
        when(accountService.updateAccountBalance(eq(1), eq(new BigDecimal("123.45")), eq(LocalDate.of(2024, 6, 1))))
                .thenReturn(updated);

        mockMvc.perform(patch("/accounts/account/1/balance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "currentBalance": 123.45,
                                    "currentBalanceDate": "2024-06-01"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentBalance").value(123.45))
                .andExpect(jsonPath("$.currentBalanceDate").value("2024-06-01"));

        verify(accountService).updateAccountBalance(1, new BigDecimal("123.45"), LocalDate.of(2024, 6, 1));
    }

    @Test
    void updateAccountBalanceReturns404ForUnknownAccountId() throws Exception {
        when(accountService.updateAccountBalance(eq(999), any(BigDecimal.class), any(LocalDate.class)))
                .thenThrow(new FileNotFoundException("This account does not exist"));

        mockMvc.perform(patch("/accounts/account/999/balance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "currentBalance": 100.00,
                                    "currentBalanceDate": "2024-06-01"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This account does not exist"));
    }

    @Test
    void updateAccountBalanceReturns400ForMissingCurrentBalance() throws Exception {
        when(accountService.updateAccountBalance(eq(1), isNull(), any(LocalDate.class)))
                .thenThrow(new IllegalArgumentException("Both currentBalance and currentBalanceDate are required"));

        mockMvc.perform(patch("/accounts/account/1/balance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "currentBalanceDate": "2024-06-01"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Both currentBalance and currentBalanceDate are required"));
    }

    @Test
    void updateAccountBalanceReturns400ForMissingCurrentBalanceDate() throws Exception {
        when(accountService.updateAccountBalance(eq(1), any(BigDecimal.class), isNull()))
                .thenThrow(new IllegalArgumentException("Both currentBalance and currentBalanceDate are required"));

        mockMvc.perform(patch("/accounts/account/1/balance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "currentBalance": 100.00
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Both currentBalance and currentBalanceDate are required"));
    }

    @Test
    void updateAccountBalanceAcceptsANegativeBalance() throws Exception {
        BankAccount updated = new BankAccount("Account Name", "SORT NUMBER", "ACCOUNT NUMBER",
                new BigDecimal("-50.00"), LocalDate.of(2024, 6, 1));
        when(accountService.updateAccountBalance(eq(1), eq(new BigDecimal("-50.00")), eq(LocalDate.of(2024, 6, 1))))
                .thenReturn(updated);

        mockMvc.perform(patch("/accounts/account/1/balance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "currentBalance": -50.00,
                                    "currentBalanceDate": "2024-06-01"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentBalance").value(-50.00));
    }

    @Test
    void updateAccountBalanceAcceptsAFutureBalanceDate() throws Exception {
        LocalDate future = LocalDate.now().plusYears(1);
        BankAccount updated = new BankAccount("Account Name", "SORT NUMBER", "ACCOUNT NUMBER",
                new BigDecimal("100.00"), future);
        when(accountService.updateAccountBalance(eq(1), eq(new BigDecimal("100.00")), eq(future)))
                .thenReturn(updated);

        mockMvc.perform(patch("/accounts/account/1/balance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "currentBalance": 100.00,
                                    "currentBalanceDate": "%s"
                                }
                                """.formatted(future)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentBalanceDate").value(future.toString()));
    }

    @Test
    void getAccountBalanceReturnsOpeningAndCalculatedBalance() throws Exception {
        when(accountService.getAccountBalance(1)).thenReturn(
                new AccountBalanceResponse(new BigDecimal("3000"), LocalDate.of(2026, 1, 1), new BigDecimal("6000")));

        mockMvc.perform(get("/accounts/account/1/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openingBalance").value(3000))
                .andExpect(jsonPath("$.openingBalanceDate").value("2026-01-01"))
                .andExpect(jsonPath("$.currentBalance").value(6000));
    }

    @Test
    void getAccountBalanceReturns404WhenAccountDoesNotExist() throws Exception {
        when(accountService.getAccountBalance(99)).thenThrow(new FileNotFoundException("This account does not exist"));

        mockMvc.perform(get("/accounts/account/99/balance"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This account does not exist"));
    }

    @Test
    void creatingAnAccountReturnsItWith201() throws Exception {
        BankAccount card = new BankAccount("Amex", null, null, BigDecimal.ZERO, LocalDate.of(2026, 12, 1));
        card.setAccountType(BankAccountType.CREDIT_CARD);
        when(accountService.createAccount(any())).thenReturn(card);

        mockMvc.perform(post("/accounts/account").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Amex\", \"accountType\": \"CREDIT_CARD\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountType").value("CREDIT_CARD"))
                .andExpect(jsonPath("$.sortCode").doesNotExist());
    }

    @Test
    void creatingAnAccountWithBadDetailsReturns400() throws Exception {
        when(accountService.createAccount(any())).thenThrow(new IllegalArgumentException("A sort code has 6 digits"));

        mockMvc.perform(post("/accounts/account").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("A sort code has 6 digits"));
    }

    @Test
    void editingAnAccountPassesEveryFieldThrough() throws Exception {
        BankAccount edited = new BankAccount("Joint", null, null, BigDecimal.ZERO, LocalDate.of(2026, 12, 1));
        when(accountService.updateAccount(3, new UpdateAccountRequest("Joint", "Monzo", "CURRENT", "112233", "12345678", true)))
                .thenReturn(edited);

        mockMvc.perform(patch("/accounts/account/3").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Joint\", \"bankName\": \"Monzo\", \"accountType\": \"CURRENT\", "
                                + "\"sortCode\": \"112233\", \"accountNumber\": \"12345678\", \"mainAccount\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Joint"));
    }

    @Test
    void editingReturns400ForBadDetailsAnd404ForAMissingAccount() throws Exception {
        when(accountService.updateAccount(eq(3), any())).thenThrow(new IllegalArgumentException("Give the account a name"));
        when(accountService.updateAccount(eq(4), any())).thenThrow(new FileNotFoundException("This account does not exist"));

        mockMvc.perform(patch("/accounts/account/3").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/accounts/account/4").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void banksAreSuggestionsAndTypesIncludeTheNewOnes() throws Exception {
        when(accountService.getBankSuggestions()).thenReturn(List.of("Barclays", "Monzo"));

        mockMvc.perform(get("/accounts/banks")).andExpect(status().isOk()).andExpect(jsonPath("$[1]").value("Monzo"));
        mockMvc.perform(get("/accounts/types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0]").value("CURRENT"));
    }

    @Test
    void returnsEveryAccountsSummary() throws Exception {
        when(accountService.getAccountSummaries()).thenReturn(List.of(new AccountSummaryResponse(1, "Everyday", "Barclays",
                BankAccountType.CURRENT, null, true, new BigDecimal("1842.16"), new BigDecimal("1000.00"), LocalDate.of(2026, 11, 1), null)));

        mockMvc.perform(get("/accounts/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].balance").value(1842.16))
                .andExpect(jsonPath("$[0].mainAccount").value(true));
    }

    @Test
    void returnsOneAccountsMonthOr404() throws Exception {
        when(accountService.getAccountMonth(1, YearMonth.of(2026, 12))).thenReturn(new AccountMonthResponse(
                YearMonth.of(2026, 12), new BigDecimal("2540.00"), new BigDecimal("792.65"), new BigDecimal("500.00")));
        when(accountService.getAccountMonth(2, YearMonth.of(2026, 12))).thenThrow(new FileNotFoundException("This account does not exist"));

        mockMvc.perform(get("/accounts/account/1/month").param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movedToSavings").value(500.00));
        mockMvc.perform(get("/accounts/account/2/month").param("month", "2026-12"))
                .andExpect(status().isNotFound());
    }

    @Test
    void anAccountWithoutAColumnMatchReturns204() throws Exception {
        when(columnMatchService.getMatch(1)).thenReturn(java.util.Optional.empty());

        mockMvc.perform(get("/accounts/account/1/column-match")).andExpect(status().isNoContent());
    }

    @Test
    void savingAColumnMatchReturnsItOr400() throws Exception {
        BankAccount account = new BankAccount("Card", null, null, BigDecimal.ZERO, LocalDate.of(2026, 1, 1));
        when(accountService.getAccount(1)).thenReturn(account);
        ColumnMatch match = new ColumnMatch();
        match.setDateColumn("Date");
        when(columnMatchService.saveMatch(eq(account), any())).thenReturn(match);
        when(columnMatchService.saveMatch(eq(account), eq(new ColumnMatchRequest(null, null, null, null, null, null, null, null, null, null))))
                .thenThrow(new IllegalArgumentException("Choose the date column"));

        mockMvc.perform(put("/accounts/account/1/column-match").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dateColumn\": \"Date\", \"payeeColumn\": \"Description\", \"amountColumn\": \"Amount\", \"dateFormat\": \"DAY_MONTH_YEAR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateColumn").value("Date"));
        mockMvc.perform(put("/accounts/account/1/column-match").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Choose the date column"));
    }

    @Test
    void returnsNetWorth() throws Exception {
        when(accountService.getNetWorth()).thenReturn(new NetWorthResponse(new BigDecimal("8499.76"), 7));

        mockMvc.perform(get("/accounts/net-worth"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netWorth").value(8499.76));
    }

    @Test
    void recordingABalanceReturns201Or400() throws Exception {
        when(accountService.recordBalance(eq(1), eq(new RecordBalanceRequest(new BigDecimal("12300.00"), LocalDate.of(2026, 12, 1)))))
                .thenReturn(new AccountBalance(null, new BigDecimal("12300.00"), LocalDate.of(2026, 12, 1)));
        when(accountService.recordBalance(eq(1), eq(new RecordBalanceRequest(null, null))))
                .thenThrow(new IllegalArgumentException("Enter the balance, or 0"));

        mockMvc.perform(post("/accounts/account/1/balances").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"balance\": 12300.00, \"balanceDate\": \"2026-12-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceDate").value("2026-12-01"));
        mockMvc.perform(post("/accounts/account/1/balances").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Enter the balance, or 0"));
    }

    @Test
    void deletingAMissingBalanceReturns404() throws Exception {
        doThrow(new FileNotFoundException("This balance does not exist")).when(accountService).deleteBalance(1, 5);

        mockMvc.perform(delete("/accounts/account/1/balances/5")).andExpect(status().isNotFound());
        mockMvc.perform(delete("/accounts/account/1/balances/6")).andExpect(status().isNoContent());
    }
}
