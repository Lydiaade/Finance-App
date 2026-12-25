package com.controller;

import com.dto.BudgetPeriod;
import com.dto.request.SaveBudgetsRequest;
import com.dto.response.BudgetPlanResponse;
import com.service.BudgetPlanService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
    private BudgetPlanService budgetPlanService;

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

        mockMvc.perform(put("/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startMonth\": \"2027-01\", \"carryOverBudgets\": false, \"budgets\": [{\"segmentId\": 4, \"amount\": 1200.00, \"period\": \"YEAR\"}]}"))
                .andExpect(status().isNoContent());

        verify(budgetPlanService).save(expected);
    }

    @Test
    void savingReturns400WithTheReason() throws Exception {
        doThrow(new IllegalArgumentException("The budget for Transport must be £0 or more"))
                .when(budgetPlanService).save(any(SaveBudgetsRequest.class));

        mockMvc.perform(put("/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startMonth\": \"2027-01\", \"budgets\": [{\"segmentId\": 2, \"amount\": -5}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("The budget for Transport must be £0 or more"));
    }
}
