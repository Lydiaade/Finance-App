package com.controller;

import com.dto.TransactionType;
import com.dto.request.NewMoveRequest;
import com.dto.request.NewTransactionRequest;
import com.dto.request.TransferPairRequest;
import com.dto.request.UpdateTransactionSegmentRequest;
import com.dto.request.UpdateTransactionTypeRequest;
import com.dto.response.AccountSummary;
import com.dto.response.SegmentPreviewResponse;
import com.dto.response.TransactionResponse;
import com.dto.response.TransactionRowResponse;
import com.dto.response.UpdateTransactionSegmentResponse;
import com.dto.response.UpdateTransactionTypeResponse;
import com.service.TransactionService;
import com.service.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// FM-23: the QA-identified gap - every other test for this endpoint (TransactionServiceTest)
// calls TransactionService.addManualTransaction(...) directly with hand-built Java objects,
// never exercising real Jackson (de)serialization or the actual HTTP response shape. This test
// posts real JSON through MockMvc and asserts the real 201/400 HTTP response, which is the only
// place a regression in the date-serialization fix (LocalDate + jsr310 vs the old CSV-only
// String/"d/M/yyyy" parser - the ticket's original defect, §2.3/§11 of the AC) would actually
// surface: a unit test calling the service with an already-constructed LocalDate can never catch
// a broken ISO-string-to-LocalDate deserialization path, only a real HTTP round trip can.
@WebMvcTest(TransactionController.class)
class TransactionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TransactionService transactionService;

    @MockBean
    private TransferService transferService;

    private static final String VALID_JSON = """
            {
                "date": "2024-01-15",
                "accountId": 1,
                "amount": -25.50,
                "segment": "Groceries",
                "paid_to": "Tesco",
                "memo": "Weekly shop"
            }
            """;

    // AC §8 backend #3 - fully valid payload -> 201, response body contains persisted transaction
    // including generated id. Also proves the ISO date "2024-01-15" round-trips correctly end to
    // end (both into the service as a real LocalDate, and back out in the JSON body) via real
    // Jackson (de)serialization, not a hand-built Java object.
    @Test
    void validPayloadReturns201WithPersistedTransactionBody() throws Exception {
        TransactionResponse stubbedResponse = new TransactionResponse(
                42,
                LocalDate.of(2024, 1, 15),
                new AccountSummary(1, "Current Account"),
                BigDecimal.valueOf(-25.50),
                "Groceries",
                "Tesco",
                "Weekly shop",
                TransactionType.SPENDING
        );
        when(transactionService.addManualTransaction(any(NewTransactionRequest.class)))
                .thenReturn(stubbedResponse);

        mockMvc.perform(post("/transactions/transaction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.date").value("2024-01-15"))
                .andExpect(jsonPath("$.account.id").value(1))
                .andExpect(jsonPath("$.account.name").value("Current Account"))
                .andExpect(jsonPath("$.amount").value(-25.50))
                .andExpect(jsonPath("$.segment").value("Groceries"))
                .andExpect(jsonPath("$.paid_to").value("Tesco"))
                .andExpect(jsonPath("$.memo").value("Weekly shop"));

        // Confirms the ISO date string in the JSON body was actually deserialized into a real
        // LocalDate (not left as a String, and not thrown away) before reaching the service -
        // this is the specific defect this test exists to guard against.
        org.mockito.ArgumentCaptor<NewTransactionRequest> captor =
                org.mockito.ArgumentCaptor.forClass(NewTransactionRequest.class);
        verify(transactionService).addManualTransaction(captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(LocalDate.of(2024, 1, 15), captor.getValue().date());
        org.junit.jupiter.api.Assertions.assertEquals(1, captor.getValue().accountId());
    }

    // AC §8 backend #4/#5/#6/#7 - the service rejects the request (any of the validated cases) ->
    // controller must translate IllegalArgumentException into a real 400 HTTP response with the
    // exception's message as a plain-text body, matching the existing UploadController pattern.
    @Test
    void serviceRejectionReturns400WithMessageBody() throws Exception {
        when(transactionService.addManualTransaction(any(NewTransactionRequest.class)))
                .thenThrow(new IllegalArgumentException("Amount cannot be zero"));

        mockMvc.perform(post("/transactions/transaction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Amount cannot be zero"));
    }

    // AC §2.3/§8 backend #4 - a JSON payload that omits the "accountId" key entirely must
    // deserialize accountId as null (not a default int like 0), reach the service, and result in
    // the service's explicit "Account is required" 400 rather than an int-unboxing NPE/500 - only
    // observable via a real deserialization pass, not a hand-built NewTransactionRequest.
    @Test
    void payloadMissingAccountIdKeyDeserializesAsNullAndReturns400() throws Exception {
        String jsonMissingAccountId = """
                {
                    "date": "2024-01-15",
                    "amount": -25.50,
                    "segment": "Groceries",
                    "paid_to": "Tesco",
                    "memo": "Weekly shop"
                }
                """;
        when(transactionService.addManualTransaction(any(NewTransactionRequest.class)))
                .thenThrow(new IllegalArgumentException("Account is required"));

        mockMvc.perform(post("/transactions/transaction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMissingAccountId))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Account is required"));

        org.mockito.ArgumentCaptor<NewTransactionRequest> captor =
                org.mockito.ArgumentCaptor.forClass(NewTransactionRequest.class);
        verify(transactionService).addManualTransaction(captor.capture());
        org.junit.jupiter.api.Assertions.assertNull(captor.getValue().accountId());
    }

    // ---- FM-19: GET /transactions/transaction/{id}/segment-preview ----

    @Test
    void previewEndpointReturns200WithMatchingTransactionCount() throws Exception {
        when(transactionService.previewSegmentChange(42)).thenReturn(new SegmentPreviewResponse(12));

        mockMvc.perform(get("/transactions/transaction/42/segment-preview")
                        .param("segment", "Groceries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchingTransactionCount").value(12));
    }

    @Test
    void previewEndpointReturns404ForUnknownTransactionId() throws Exception {
        when(transactionService.previewSegmentChange(999))
                .thenThrow(new FileNotFoundException("This transaction does not exist"));

        mockMvc.perform(get("/transactions/transaction/999/segment-preview")
                        .param("segment", "Groceries"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This transaction does not exist"));
    }

    // ---- FM-19: PATCH /transactions/transaction/{id}/segment ----

    @Test
    void updateSegmentEndpointReturns200WithUpdatedTransactionAndRenamedCount() throws Exception {
        TransactionResponse updatedTransaction = new TransactionResponse(
                42, LocalDate.of(2024, 1, 15), new AccountSummary(1, "Current Account"),
                BigDecimal.valueOf(-25.50), "Groceries", "Tesco", "Weekly shop", TransactionType.SPENDING);
        when(transactionService.updateTransactionSegment(eq(42), any(UpdateTransactionSegmentRequest.class)))
                .thenReturn(new UpdateTransactionSegmentResponse(updatedTransaction, 3));

        mockMvc.perform(patch("/transactions/transaction/42/segment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "segment": "Groceries",
                                    "applyToExisting": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction.id").value(42))
                .andExpect(jsonPath("$.transaction.segment").value("Groceries"))
                .andExpect(jsonPath("$.updatedTransactionCount").value(3));
    }

    @Test
    void updateSegmentEndpointReturns400ForBlankSegment() throws Exception {
        when(transactionService.updateTransactionSegment(anyInt(), any(UpdateTransactionSegmentRequest.class)))
                .thenThrow(new IllegalArgumentException("Segment is required"));

        mockMvc.perform(patch("/transactions/transaction/42/segment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "segment": "",
                                    "applyToExisting": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Segment is required"));
    }

    @Test
    void updateSegmentEndpointReturns404ForUnknownTransactionId() throws Exception {
        when(transactionService.updateTransactionSegment(eq(999), any(UpdateTransactionSegmentRequest.class)))
                .thenThrow(new FileNotFoundException("This transaction does not exist"));

        mockMvc.perform(patch("/transactions/transaction/999/segment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "segment": "Groceries",
                                    "applyToExisting": false
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This transaction does not exist"));
    }

    @Test
    void updateTypeEndpointReturns200WithUpdatedTransactionAndCount() throws Exception {
        TransactionResponse updatedTransaction = new TransactionResponse(
                42, LocalDate.of(2024, 1, 15), new AccountSummary(1, "Current Account"),
                BigDecimal.valueOf(-250), "Undefined", "BARCLAYCARD", "", TransactionType.TRANSFER);
        when(transactionService.updateTransactionType(eq(42), eq(new UpdateTransactionTypeRequest(TransactionType.TRANSFER, true))))
                .thenReturn(new UpdateTransactionTypeResponse(updatedTransaction, 3));

        mockMvc.perform(patch("/transactions/transaction/42/type")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\": \"TRANSFER\", \"applyToExisting\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction.type").value("TRANSFER"))
                .andExpect(jsonPath("$.updatedTransactionCount").value(3));
    }

    @Test
    void updateTypeEndpointReturns400WhenTypeIsMissing() throws Exception {
        when(transactionService.updateTransactionType(eq(42), any(UpdateTransactionTypeRequest.class)))
                .thenThrow(new IllegalArgumentException("Type is required"));

        mockMvc.perform(patch("/transactions/transaction/42/type")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applyToExisting\": false}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Type is required"));
    }

    @Test
    void updateTypeEndpointReturns400ForAnUnknownType() throws Exception {
        mockMvc.perform(patch("/transactions/transaction/42/type")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\": \"SAVINGS\", \"applyToExisting\": false}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateTypeEndpointReturns404ForAnUnknownTransaction() throws Exception {
        when(transactionService.updateTransactionType(eq(999), any(UpdateTransactionTypeRequest.class)))
                .thenThrow(new FileNotFoundException("This transaction does not exist"));

        mockMvc.perform(patch("/transactions/transaction/999/type")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\": \"TRANSFER\", \"applyToExisting\": false}"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This transaction does not exist"));
    }

    @Test
    void typePreviewReturnsTheNumberOfOtherTransactionsFromThePayee() throws Exception {
        when(transactionService.previewTypeChange(42)).thenReturn(new SegmentPreviewResponse(5));

        mockMvc.perform(get("/transactions/transaction/42/type-preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchingTransactionCount").value(5));
    }

    @Test
    void typePreviewReturns404ForAnUnknownTransaction() throws Exception {
        when(transactionService.previewTypeChange(999)).thenThrow(new FileNotFoundException("This transaction does not exist"));

        mockMvc.perform(get("/transactions/transaction/999/type-preview"))
                .andExpect(status().isNotFound());
    }

    @Test
    void searchPassesEveryFilterThrough() throws Exception {
        when(transactionService.searchTransactions(1, 10, "asda", YearMonth.of(2026, 12), 3, "Transport", false))
                .thenReturn(new PageImpl<>(List.of(new TransactionRowResponse(5, LocalDate.of(2026, 12, 20), BigDecimal.valueOf(-42.18),
                        "Debit", "ASDA", "", "Transport", TransactionType.SPENDING, "Everyday account")), PageRequest.of(1, 10), 11));

        mockMvc.perform(get("/transactions/search")
                        .param("page", "1").param("size", "10").param("search", "asda").param("month", "2026-12")
                        .param("accountId", "3").param("segment", "Transport").param("uncategorised", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(11))
                .andExpect(jsonPath("$.content[0].accountName").value("Everyday account"));
    }

    @Test
    void searchDefaultsToTheFirstPageOfTwentyFive() throws Exception {
        when(transactionService.searchTransactions(0, 25, null, null, null, null, null))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 25), 0));

        mockMvc.perform(get("/transactions/search")).andExpect(status().isOk());
    }

    @Test
    void searchReturns400ForABadPageSize() throws Exception {
        when(transactionService.searchTransactions(0, 500, null, null, null, null, null))
                .thenThrow(new IllegalArgumentException("Page must be 0 or more and size between 1 and 100"));

        mockMvc.perform(get("/transactions/search").param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Page must be 0 or more and size between 1 and 100"));
    }

    @Test
    void segmentUpdateAcceptsRememberForPayee() throws Exception {
        TransactionResponse updated = new TransactionResponse(42, LocalDate.of(2024, 1, 15), new AccountSummary(1, "Current Account"),
                BigDecimal.valueOf(-12.40), "Personal care", "Boots", "", TransactionType.SPENDING);
        when(transactionService.updateTransactionSegment(eq(42), eq(new UpdateTransactionSegmentRequest("Personal care", false, false))))
                .thenReturn(new UpdateTransactionSegmentResponse(updated, 0));

        mockMvc.perform(patch("/transactions/transaction/42/segment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"segment\": \"Personal care\", \"applyToExisting\": false, \"rememberForPayee\": false}"))
                .andExpect(status().isOk());
    }

    @Test
    void creatingAMoveReturnsItsFirstSideOr400() throws Exception {
        TransactionRowResponse out = new TransactionRowResponse(7, LocalDate.of(2026, 12, 15), BigDecimal.valueOf(-500),
                "Transfer", "Rainy day", "", "Undefined", TransactionType.TRANSFER, "Everyday", 2, "Rainy day", true);
        when(transferService.createMove(new NewMoveRequest(1, 2, new BigDecimal("500"), LocalDate.of(2026, 12, 15)))).thenReturn(out);
        when(transferService.createMove(new NewMoveRequest(1, 1, new BigDecimal("500"), LocalDate.of(2026, 12, 15))))
                .thenThrow(new IllegalArgumentException("Choose two different accounts"));

        mockMvc.perform(post("/transactions/move").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\": 1, \"toAccountId\": 2, \"amount\": 500, \"date\": \"2026-12-15\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transferAccountName").value("Rainy day"));
        mockMvc.perform(post("/transactions/move").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\": 1, \"toAccountId\": 1, \"amount\": 500, \"date\": \"2026-12-15\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Choose two different accounts"));
    }

    @Test
    void settingAMovesAccountReturns200Or404() throws Exception {
        when(transferService.setTransferAccount(eq(5), any())).thenReturn(new TransactionRowResponse(5, LocalDate.of(2026, 12, 15),
                BigDecimal.valueOf(-500), "Debit", "RAINY DAY", "", "Undefined", TransactionType.TRANSFER, "Everyday", 2, "Rainy day", false));
        when(transferService.setTransferAccount(eq(6), any())).thenThrow(new FileNotFoundException("This transaction does not exist"));

        mockMvc.perform(put("/transactions/transaction/5/move").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\": 2, \"rememberForPayee\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transferAccountId").value(2));
        mockMvc.perform(put("/transactions/transaction/6/move").contentType(MediaType.APPLICATION_JSON).content("{\"accountId\": 2}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void suggestionsCanBeLinkedOrDismissed() throws Exception {
        when(transferService.getSuggestions()).thenReturn(List.of());
        when(transferService.linkPair(new TransferPairRequest(1, 2))).thenThrow(new IllegalArgumentException("Both sides are in the same account"));

        mockMvc.perform(get("/transactions/moves/suggestions")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(post("/transactions/moves/link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outTransactionId\": 1, \"inTransactionId\": 2}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/transactions/moves/dismiss").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outTransactionId\": 1, \"inTransactionId\": 2}"))
                .andExpect(status().isNoContent());
    }
}
