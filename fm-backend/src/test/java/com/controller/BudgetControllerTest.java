package com.controller;

import com.dto.BudgetPeriod;
import com.dto.request.SaveBudgetsRequest;
import com.dto.request.SetBudgetRequest;
import com.dto.response.BudgetPlanResponse;
import com.dto.response.BudgetResponse;
import com.service.BudgetPlanService;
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

    @MockBean
    private BudgetPlanService budgetPlanService;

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

    private BudgetPlanResponse plan(YearMonth month) {
        return new BudgetPlanResponse(month, new BigDecimal("2290.00"), true, null, List.of(
                new BudgetPlanResponse.Line(4, "Holidays", "Lifestyle", new BigDecimal("85.00"), new BigDecimal("100.00"), new BigDecimal("1200.00"), BudgetPeriod.YEAR)));
    }

    @Test
    void planDefaultsToThisMonthAndShowsHowEachBudgetWasEntered() throws Exception {
        when(budgetPlanService.getPlan(YearMonth.now())).thenReturn(plan(YearMonth.now()));

        mockMvc.perform(get("/budgets/plan"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableIncomeAverage").value(2290.00))
                .andExpect(jsonPath("$.lines[0].enteredAmount").value(1200.00))
                .andExpect(jsonPath("$.lines[0].period").value("YEAR"));
    }

    @Test
    void planForAChosenMonth() throws Exception {
        when(budgetPlanService.getPlan(YearMonth.of(2027, 1))).thenReturn(plan(YearMonth.of(2027, 1)));

        mockMvc.perform(get("/budgets/plan").param("month", "2027-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startMonth").value("2027-01"));
    }

    @Test
    void savesSeveralBudgetsAtOnce() throws Exception {
        SaveBudgetsRequest expected = new SaveBudgetsRequest(YearMonth.of(2027, 1), false,
                List.of(new SaveBudgetsRequest.Entry(4, new BigDecimal("1200.00"), BudgetPeriod.YEAR)));
        when(budgetPlanService.save(expected)).thenReturn(plan(YearMonth.of(2027, 1)));

        mockMvc.perform(put("/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startMonth\": \"2027-01\", \"carryOverBudgets\": false, \"budgets\": [{\"segmentId\": 4, \"amount\": 1200.00, \"period\": \"YEAR\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].segmentName").value("Holidays"));
    }

    @Test
    void savingReturns400WithTheReason() throws Exception {
        when(budgetPlanService.save(any(SaveBudgetsRequest.class)))
                .thenThrow(new IllegalArgumentException("The budget for Transport must be £0 or more"));

        mockMvc.perform(put("/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startMonth\": \"2027-01\", \"budgets\": [{\"segmentId\": 2, \"amount\": -5}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("The budget for Transport must be £0 or more"));
    }
}
