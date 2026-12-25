package com.controller;

import com.dto.Segment;
import com.dto.SegmentGroup;
import com.dto.SegmentRole;
import com.dto.request.RenameSegmentRequest;
import com.dto.response.SegmentTransactionCountResponse;
import com.dto.response.MergePreviewResponse;
import com.dto.response.MergeSegmentResponse;
import com.dto.response.RenameSegmentResponse;
import com.dto.response.SegmentUsageResponse;
import com.service.SegmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.FileNotFoundException;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// FM-19 follow-up (project-lead feedback on PR #30): HTTP-level coverage for the three new/changed
// Segment endpoints - usage check, cascading rename, and the now-checked delete. Complements
// SegmentServiceTest's unit-level coverage of the actual cascade logic.
@WebMvcTest(SegmentController.class)
class SegmentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SegmentService segmentService;

    // ---- GET /segments/segment/{id}/usage ----

    @Test
    void usageEndpointReturns200WithTransactionCount() throws Exception {
        when(segmentService.getSegmentUsage(7)).thenReturn(new SegmentUsageResponse(12));

        mockMvc.perform(get("/segments/segment/7/usage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionCount").value(12));
    }

    @Test
    void usageEndpointReturns404ForUnknownSegmentId() throws Exception {
        when(segmentService.getSegmentUsage(999))
                .thenThrow(new FileNotFoundException("This segment does not exist"));

        mockMvc.perform(get("/segments/segment/999/usage"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This segment does not exist"));
    }

    // ---- PATCH /segments/segment/{id} ----

    @Test
    void renameEndpointReturns200WithUpdatedSegmentAndCascadeCounts() throws Exception {
        Segment renamed = new Segment("Food");
        renamed.setId(7);
        when(segmentService.renameSegment(eq(7), any(String.class)))
                .thenReturn(new RenameSegmentResponse(renamed, 3, 1));

        mockMvc.perform(patch("/segments/segment/7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Food"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.segment.name").value("Food"))
                .andExpect(jsonPath("$.updatedTransactionCount").value(3))
                .andExpect(jsonPath("$.updatedRuleCount").value(1));
    }

    @Test
    void renameEndpointReturns400ForCollisionWithADifferentSegment() throws Exception {
        when(segmentService.renameSegment(eq(7), any(String.class)))
                .thenThrow(new IllegalArgumentException("A different segment named 'Food' already exists"));

        mockMvc.perform(patch("/segments/segment/7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Food"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("A different segment named 'Food' already exists"));
    }

    @Test
    void renameEndpointReturns404ForUnknownSegmentId() throws Exception {
        when(segmentService.renameSegment(eq(999), any(String.class)))
                .thenThrow(new FileNotFoundException("This segment does not exist"));

        mockMvc.perform(patch("/segments/segment/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Food"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This segment does not exist"));
    }

    // ---- DELETE /segments/segment/{id} ----

    @Test
    void deleteEndpointReturns204OnSuccess() throws Exception {
        mockMvc.perform(delete("/segments/segment/7"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteEndpointReturns404ForUnknownSegmentId() throws Exception {
        org.mockito.Mockito.doThrow(new FileNotFoundException("This segment does not exist"))
                .when(segmentService).deleteSegment(anyInt());

        mockMvc.perform(delete("/segments/segment/999"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("This segment does not exist"));
    }

    @Test
    void setRoleEndpointReturnsTheUpdatedSegment() throws Exception {
        when(segmentService.setSegmentRole(7, SegmentRole.SAVINGS)).thenReturn(new Segment("House deposit", SegmentRole.SAVINGS));

        mockMvc.perform(patch("/segments/segment/7/role")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"SAVINGS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SAVINGS"));
    }

    @Test
    void setRoleEndpointRejectsAMissingOrUnknownRoleAndAnUnknownSegment() throws Exception {
        when(segmentService.setSegmentRole(7, null)).thenThrow(new IllegalArgumentException("Role is required"));
        when(segmentService.setSegmentRole(8, SegmentRole.GIVING)).thenThrow(new FileNotFoundException("This segment does not exist"));

        mockMvc.perform(patch("/segments/segment/7/role").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Role is required"));
        mockMvc.perform(patch("/segments/segment/7/role").contentType(MediaType.APPLICATION_JSON).content("{\"role\": \"BONUS\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/segments/segment/8/role").contentType(MediaType.APPLICATION_JSON).content("{\"role\": \"GIVING\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void groupsEndpointReturnsGroupsInOrder() throws Exception {
        when(segmentService.getGroups()).thenReturn(List.of(new SegmentGroup("Income", 0), new SegmentGroup("Giving", 1)));

        mockMvc.perform(get("/segments/groups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Income"))
                .andExpect(jsonPath("$[1].position").value(1));
    }

    @Test
    void setGroupEndpointReturnsTheUpdatedSegment() throws Exception {
        Segment car = new Segment("Car");
        car.setGroup(new SegmentGroup("Transport", 4));
        when(segmentService.setSegmentGroup(7, 3)).thenReturn(car);

        mockMvc.perform(patch("/segments/segment/7/group")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupId\": 3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.group.name").value("Transport"));
    }

    @Test
    void setGroupEndpointAcceptsNoGroup() throws Exception {
        when(segmentService.setSegmentGroup(7, null)).thenReturn(new Segment("Car"));

        mockMvc.perform(patch("/segments/segment/7/group")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupId\": null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.group").isEmpty());
    }

    @Test
    void setGroupEndpointReturns400ForAnUnknownGroupAnd404ForAnUnknownSegment() throws Exception {
        when(segmentService.setSegmentGroup(7, 99)).thenThrow(new IllegalArgumentException("This group does not exist"));
        when(segmentService.setSegmentGroup(8, 3)).thenThrow(new FileNotFoundException("This segment does not exist"));

        mockMvc.perform(patch("/segments/segment/7/group").contentType(MediaType.APPLICATION_JSON).content("{\"groupId\": 99}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("This group does not exist"));
        mockMvc.perform(patch("/segments/segment/8/group").contentType(MediaType.APPLICATION_JSON).content("{\"groupId\": 3}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void mergeEndpointReturnsTheTargetAndCounts() throws Exception {
        when(segmentService.mergeSegment(3, 5)).thenReturn(new MergeSegmentResponse(new Segment("Transport"), 4, 1));

        mockMvc.perform(post("/segments/segment/3/merge").contentType(MediaType.APPLICATION_JSON).content("{\"targetSegmentId\": 5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.segment.name").value("Transport"))
                .andExpect(jsonPath("$.movedTransactionCount").value(4));
    }

    @Test
    void mergeEndpointReturns400WithTheReasonAnd404ForAnUnknownSegment() throws Exception {
        when(segmentService.mergeSegment(3, 3)).thenThrow(new IllegalArgumentException("A segment can't be merged into itself"));
        when(segmentService.mergeSegment(3, 99)).thenThrow(new FileNotFoundException("This segment does not exist"));

        mockMvc.perform(post("/segments/segment/3/merge").contentType(MediaType.APPLICATION_JSON).content("{\"targetSegmentId\": 3}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("A segment can't be merged into itself"));
        mockMvc.perform(post("/segments/segment/3/merge").contentType(MediaType.APPLICATION_JSON).content("{\"targetSegmentId\": 99}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void archiveEndpointReturnsTheSegment() throws Exception {
        Segment archived = new Segment("Car");
        archived.setArchived(true);
        when(segmentService.setArchived(3, true)).thenReturn(archived);

        mockMvc.perform(patch("/segments/segment/3/archive").contentType(MediaType.APPLICATION_JSON).content("{\"archived\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));
    }

    @Test
    void deletingASegmentInUseReturns400WithTheReason() throws Exception {
        doThrow(new IllegalArgumentException("'Car' is used by 2 transactions. Merge it into another segment or archive it instead."))
                .when(segmentService).deleteSegment(3);

        mockMvc.perform(delete("/segments/segment/3"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("'Car' is used by 2 transactions. Merge it into another segment or archive it instead."));
    }

    @Test
    void groupEndpointsCreateRenameMoveAndDelete() throws Exception {
        when(segmentService.createGroup("Pets")).thenReturn(new SegmentGroup("Pets", 6));
        when(segmentService.renameGroup(4, "Animals")).thenReturn(new SegmentGroup("Animals", 6));
        when(segmentService.moveGroup(4, "up")).thenReturn(List.of(new SegmentGroup("Animals", 0)));

        mockMvc.perform(post("/segments/groups").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Pets\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Pets"));
        mockMvc.perform(patch("/segments/groups/4").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Animals\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Animals"));
        mockMvc.perform(post("/segments/groups/4/move").contentType(MediaType.APPLICATION_JSON).content("{\"direction\": \"up\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Animals"));
        mockMvc.perform(delete("/segments/groups/4"))
                .andExpect(status().isNoContent());
    }

    @Test
    void groupEndpointsReturn400WithTheReason() throws Exception {
        when(segmentService.createGroup("Income")).thenThrow(new IllegalArgumentException("A group named 'Income' already exists"));
        doThrow(new IllegalArgumentException("Move this group's segments to another group before deleting it"))
                .when(segmentService).deleteGroup(2);

        mockMvc.perform(post("/segments/groups").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Income\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("A group named 'Income' already exists"));
        mockMvc.perform(delete("/segments/groups/2"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Move this group's segments to another group before deleting it"));
    }

    @Test
    void addingASegmentReturnsItOrTheReasonItWasRefused() throws Exception {
        when(segmentService.addSegment("Pets")).thenReturn(new Segment("Pets"));
        when(segmentService.addSegment("Car")).thenThrow(new IllegalArgumentException("A segment named 'Car' already exists"));

        mockMvc.perform(post("/segments/segment").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Pets\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Pets"));
        mockMvc.perform(post("/segments/segment").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Car\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("A segment named 'Car' already exists"));
    }

    @Test
    void mergePreviewReturnsWhatWouldMove() throws Exception {
        when(segmentService.previewMerge(3)).thenReturn(new MergePreviewResponse(12, 2, null));

        mockMvc.perform(get("/segments/segment/3/merge-preview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionCount").value(12))
                .andExpect(jsonPath("$.ruleCount").value(2))
                .andExpect(jsonPath("$.monthlyBudget").isEmpty());
    }

    @Test
    void returnsEachSegmentsTransactionCount() throws Exception {
        when(segmentService.getTransactionCounts()).thenReturn(List.of(new SegmentTransactionCountResponse(3, 36)));

        mockMvc.perform(get("/segments/transaction-counts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].segmentId").value(3))
                .andExpect(jsonPath("$[0].transactionCount").value(36));
    }

    @Test
    void aSegmentCanBeMarkedAsCountingTowardsTheIsaAllowance() throws Exception {
        Segment isa = new Segment("ISA");
        isa.setCountsTowardsIsa(true);
        when(segmentService.setCountsTowardsIsa(4, true)).thenReturn(isa);

        mockMvc.perform(patch("/segments/segment/4/isa").contentType(MediaType.APPLICATION_JSON).content("{\"countsTowardsIsa\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countsTowardsIsa").value(true));
    }

    @Test
    void aSegmentCanBeSetAside() throws Exception {
        Segment bills = new Segment("Bills");
        bills.setSetAside(true);
        when(segmentService.setSetAside(4, true)).thenReturn(bills);

        mockMvc.perform(patch("/segments/segment/4/set-aside").contentType(MediaType.APPLICATION_JSON).content("{\"setAside\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.setAside").value(true));
    }
}
