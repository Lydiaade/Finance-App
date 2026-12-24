package com.controller;

import com.dto.response.MonthSummaryResponse;
import com.dto.response.MonthlyDashboardResponse;
import com.service.DashboardService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
class DashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DashboardService dashboardService;

    private MonthlyDashboardResponse emptyMonth(YearMonth month) {
        BigDecimal zero = BigDecimal.ZERO;
        return new MonthlyDashboardResponse(month,
                new MonthSummaryResponse(zero, zero, zero, zero, zero, zero, zero, null), List.of(), List.of(), List.of());
    }

    @Test
    void returnsTheRequestedMonth() throws Exception {
        when(dashboardService.getMonth(YearMonth.of(2026, 3))).thenReturn(emptyMonth(YearMonth.of(2026, 3)));

        mockMvc.perform(get("/dashboard").param("month", "2026-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-03"))
                .andExpect(jsonPath("$.summary.savingsRate").isEmpty());
    }

    @Test
    void defaultsToThisMonth() throws Exception {
        YearMonth now = YearMonth.now();
        when(dashboardService.getMonth(now)).thenReturn(emptyMonth(now));

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value(now.toString()));
    }

    @Test
    void rejectsAMonthInTheWrongFormat() throws Exception {
        mockMvc.perform(get("/dashboard").param("month", "March"))
                .andExpect(status().isBadRequest());
    }
}
