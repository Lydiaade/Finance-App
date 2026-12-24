package com.controller;

import com.dto.request.NewPayeeRuleRequest;
import com.dto.response.NewPayeeRuleResponse;
import com.dto.response.PayeeRulePreviewResponse;
import com.dto.response.PayeeRuleResponse;
import com.service.PayeeRuleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.FileNotFoundException;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PayeeRuleController.class)
class PayeeRuleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PayeeRuleService payeeRuleService;

    @Test
    void listsContainsRules() throws Exception {
        when(payeeRuleService.getContainsRules()).thenReturn(List.of(new PayeeRuleResponse(5, "ASDA", "Supermarket")));

        mockMvc.perform(get("/payee-rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].pattern").value("ASDA"))
                .andExpect(jsonPath("$[0].segment").value("Supermarket"));
    }

    @Test
    void previewReturnsTheUncategorisedCount() throws Exception {
        when(payeeRuleService.previewContainsRule("ASDA")).thenReturn(new PayeeRulePreviewResponse(4));

        mockMvc.perform(get("/payee-rules/preview").param("pattern", "ASDA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchingUncategorisedCount").value(4));
    }

    @Test
    void previewReturns400ForATooShortPattern() throws Exception {
        when(payeeRuleService.previewContainsRule("A")).thenThrow(new IllegalArgumentException("Enter at least 3 characters"));

        mockMvc.perform(get("/payee-rules/preview").param("pattern", "A"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Enter at least 3 characters"));
    }

    @Test
    void createsARule() throws Exception {
        when(payeeRuleService.createContainsRule(new NewPayeeRuleRequest("ASDA", "Supermarket", true)))
                .thenReturn(new NewPayeeRuleResponse(new PayeeRuleResponse(5, "ASDA", "Supermarket"), 4));

        mockMvc.perform(post("/payee-rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pattern\": \"ASDA\", \"segment\": \"Supermarket\", \"applyToUncategorised\": true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rule.id").value(5))
                .andExpect(jsonPath("$.updatedTransactionCount").value(4));
    }

    @Test
    void createReturns400WithTheReason() throws Exception {
        when(payeeRuleService.createContainsRule(any(NewPayeeRuleRequest.class)))
                .thenThrow(new IllegalArgumentException("Choose an existing segment"));

        mockMvc.perform(post("/payee-rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pattern\": \"ASDA\", \"segment\": \"Nope\", \"applyToUncategorised\": false}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Choose an existing segment"));
    }

    @Test
    void deletesARuleOrReturns404() throws Exception {
        doThrow(new FileNotFoundException("This rule does not exist")).when(payeeRuleService).deleteContainsRule(99);

        mockMvc.perform(delete("/payee-rules/5")).andExpect(status().isNoContent());
        mockMvc.perform(delete("/payee-rules/99")).andExpect(status().isNotFound());
    }
}
