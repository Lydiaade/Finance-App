package com.controller;

import com.dto.response.SegmentDifferenceResponse;
import com.dto.response.PayeeSpendingResponse;
import com.dto.response.MonthDifferencesResponse;
import com.dto.response.MonthSummaryResponse;
import com.dto.response.MonthlyDashboardResponse;
import com.dto.response.YearDashboardResponse;
import com.service.DashboardService;
import com.service.MonthInsightsService;
import com.service.YearService;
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

    @MockBean
    private MonthInsightsService monthInsightsService;

    @MockBean
    private YearService yearService;

    private MonthlyDashboardResponse emptyMonth(YearMonth month) {
        BigDecimal zero = BigDecimal.ZERO;
        return new MonthlyDashboardResponse(month,
                new MonthSummaryResponse(zero, zero, zero, zero, zero, zero, zero, null), List.of(), List.of(), List.of());
    }

    @Test
    void returnsTwelveMonthsFromTheStartMonth() throws Exception {
        YearMonth start = YearMonth.of(2026, 4);
        BigDecimal zero = BigDecimal.ZERO;
        MonthSummaryResponse summary = new MonthSummaryResponse(zero, zero, zero, zero, zero, zero, zero, null);
        when(yearService.getYear(start)).thenReturn(new YearDashboardResponse(start, List.of(start), 1, List.of(),
                null, new BigDecimal("22499.76"), null, List.of(), List.of(summary), summary, null, List.of()));

        mockMvc.perform(get("/dashboard/year").param("start", "2026-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.start").value("2026-04"))
                .andExpect(jsonPath("$.months[0]").value("2026-04"))
                .andExpect(jsonPath("$.netWorthEnd").value(22499.76));
    }

    @Test
    void aYearNeedsAStartMonth() throws Exception {
        mockMvc.perform(get("/dashboard/year"))
                .andExpect(status().isBadRequest());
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

    @Test
    void returnsWhatsDifferentAndASegmentsPayees() throws Exception {
        when(monthInsightsService.getDifferences(YearMonth.of(2026, 12))).thenReturn(new MonthDifferencesResponse(
                YearMonth.of(2026, 12), 20, false, List.of(new SegmentDifferenceResponse("Food",
                new BigDecimal("186.40"), new BigDecimal("148.20"), new BigDecimal("38.20")))));
        when(monthInsightsService.getPayees(YearMonth.of(2026, 12), "Food"))
                .thenReturn(List.of(new PayeeSpendingResponse("ASDA", new BigDecimal("62.00"))));
        when(monthInsightsService.getPayees(YearMonth.of(2026, 12), " "))
                .thenThrow(new IllegalArgumentException("Choose a segment"));

        mockMvc.perform(get("/dashboard/differences").param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.throughDay").value(20))
                .andExpect(jsonPath("$.segments[0].difference").value(38.20));
        mockMvc.perform(get("/dashboard/payees").param("month", "2026-12").param("segment", "Food"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].payee").value("ASDA"));
        mockMvc.perform(get("/dashboard/payees").param("month", "2026-12").param("segment", " "))
                .andExpect(status().isBadRequest());
    }
}
