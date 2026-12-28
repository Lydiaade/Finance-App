package com.controller;

import com.dto.request.IsaAllowanceRequest;
import com.dto.response.IsaAllowanceResponse;
import com.service.IsaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(IsaController.class)
class IsaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IsaService isaService;

    private IsaAllowanceResponse year() {
        return new IsaAllowanceResponse(2026, "2026/27", LocalDate.of(2026, 4, 6), LocalDate.of(2027, 4, 5),
                new BigDecimal("20000.00"), null, new BigDecimal("3000.00"), new BigDecimal("17000.00"), List.of("ISA"),
                List.of(), BigDecimal.ZERO, null, new BigDecimal("4000.00"), BigDecimal.ZERO, null);
    }

    @Test
    void returnsThisTaxYearOrTheOneAskedFor() throws Exception {
        when(isaService.getAllowance(null)).thenReturn(year());
        when(isaService.getAllowance(2026)).thenReturn(year());

        mockMvc.perform(get("/isa/allowance")).andExpect(status().isOk()).andExpect(jsonPath("$.left").value(17000.00));
        mockMvc.perform(get("/isa/allowance").param("taxYear", "2026")).andExpect(status().isOk())
                .andExpect(jsonPath("$.label").value("2026/27"));
    }

    @Test
    void settingTheAllowanceReturnsTheYearOr400() throws Exception {
        when(isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("20000")))).thenReturn(year());
        when(isaService.setAllowance(2026, new IsaAllowanceRequest(new BigDecimal("-1"))))
                .thenThrow(new IllegalArgumentException("The allowance must be £0 or more"));

        mockMvc.perform(put("/isa/allowance/2026").contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 20000}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paidIn").value(3000.00));
        mockMvc.perform(put("/isa/allowance/2026").contentType(MediaType.APPLICATION_JSON).content("{\"amount\": -1}"))
                .andExpect(status().isBadRequest()).andExpect(content().string("The allowance must be £0 or more"));
    }
}
