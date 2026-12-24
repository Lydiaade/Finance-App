package com.controller;

import com.dto.request.SetBudgetRequest;
import com.dto.response.BudgetResponse;
import com.service.BudgetService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BudgetController.class)
class BudgetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BudgetService budgetService;

    @Test
    void listsBudgetsWithTheMonthAsYearAndMonth() throws Exception {
        when(budgetService.getBudgets()).thenReturn(List.of(
                new BudgetResponse(3, "Car", new BigDecimal("100.00"), YearMonth.of(2026, 4))));

        mockMvc.perform(get("/budgets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].segmentName").value("Car"))
                .andExpect(jsonPath("$[0].monthlyAmount").value(100.00))
                .andExpect(jsonPath("$[0].startMonth").value("2026-04"));
    }

    @Test
    void setsABudgetFromTheRequestBody() throws Exception {
        SetBudgetRequest expected = new SetBudgetRequest(new BigDecimal("83.33"), YearMonth.of(2026, 4));
        when(budgetService.setBudget(3, expected))
                .thenReturn(new BudgetResponse(3, "Car", new BigDecimal("83.33"), YearMonth.of(2026, 4)));

        mockMvc.perform(put("/budgets/segment/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monthlyAmount\": 83.33, \"startMonth\": \"2026-04\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyAmount").value(83.33));
    }

    @Test
    void returns400WithTheReasonForAnInvalidBudget() throws Exception {
        when(budgetService.setBudget(eq(3), any(SetBudgetRequest.class)))
                .thenThrow(new IllegalArgumentException("Monthly amount cannot be negative"));

        mockMvc.perform(put("/budgets/segment/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monthlyAmount\": -1, \"startMonth\": \"2026-04\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Monthly amount cannot be negative"));
    }

    @Test
    void returns404ForAnUnknownSegment() throws Exception {
        when(budgetService.setBudget(eq(99), any(SetBudgetRequest.class)))
                .thenThrow(new FileNotFoundException("This segment does not exist"));

        mockMvc.perform(put("/budgets/segment/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monthlyAmount\": 10, \"startMonth\": \"2026-04\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletesASegmentsBudgets() throws Exception {
        mockMvc.perform(delete("/budgets/segment/3"))
                .andExpect(status().isNoContent());

        verify(budgetService).deleteBudgets(3);
    }
}
