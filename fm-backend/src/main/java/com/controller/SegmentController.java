package com.controller;

import com.dto.Segment;
import com.dto.Transaction;
import com.dto.request.NewSegmentRequest;
import com.dto.request.NewTransactionRequest;
import com.dto.SegmentGroup;
import com.dto.request.ArchiveSegmentRequest;
import com.dto.request.MergeSegmentRequest;
import com.dto.request.MoveSegmentGroupRequest;
import com.dto.request.RenameSegmentRequest;
import com.dto.request.SegmentGroupRequest;
import com.dto.request.SetSegmentGroupRequest;
import com.dto.request.SegmentIsaRequest;
import com.dto.request.SegmentSetAsideRequest;
import com.dto.request.SetSegmentRoleRequest;
import com.dto.response.RenameSegmentResponse;
import com.dto.response.SegmentTransactionCountResponse;
import com.dto.response.SegmentUsageResponse;
import com.service.SegmentService;
import com.service.TransactionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.FileNotFoundException;
import java.util.List;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/segments")
public class SegmentController {

    private static final Logger log = LoggerFactory.getLogger(SegmentController.class);

    @Autowired
    private SegmentService segmentService;

    @GetMapping
    public ResponseEntity<List<Segment>> getSegments() {
        return new ResponseEntity<>(segmentService.getAllSegments(), HttpStatus.OK);
    }

    @GetMapping("/transaction-counts")
    public ResponseEntity<List<SegmentTransactionCountResponse>> getTransactionCounts() {
        return new ResponseEntity<>(segmentService.getTransactionCounts(), HttpStatus.OK);
    }

    @GetMapping("/groups")
    public ResponseEntity<List<SegmentGroup>> getGroups() {
        return new ResponseEntity<>(segmentService.getGroups(), HttpStatus.OK);
    }

    @PatchMapping("/segment/{id}/group")
    public ResponseEntity<?> setSegmentGroup(@PathVariable("id") int id, @RequestBody SetSegmentGroupRequest request) {
        try {
            return new ResponseEntity<>(segmentService.setSegmentGroup(id, request.groupId()), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PatchMapping("/segment/{id}/role")
    public ResponseEntity<?> setSegmentRole(@PathVariable("id") int id, @RequestBody SetSegmentRoleRequest request) {
        try {
            return new ResponseEntity<>(segmentService.setSegmentRole(id, request.role()), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/segment")
    public ResponseEntity<?> addSegment(@RequestBody NewSegmentRequest request) {
        try {
            return new ResponseEntity<>(segmentService.addSegment(request.name()), HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping("/segment/{id}/merge-preview")
    public ResponseEntity<?> previewMerge(@PathVariable("id") int id) {
        return respond(() -> segmentService.previewMerge(id));
    }

    // FM-19 follow-up: read-only usage check backing the "what's linked to this segment"
    // confirmation modal shown before a rename or delete.
    @GetMapping("/segment/{id}/usage")
    public ResponseEntity<?> getSegmentUsage(@PathVariable("id") int id) {
        try {
            SegmentUsageResponse response = segmentService.getSegmentUsage(id);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    // FM-19 follow-up: cascading rename - see SegmentService.renameSegment for exactly what's
    // updated and the case-insensitive-collision rejection.
    @PatchMapping("/segment/{id}")
    public ResponseEntity<?> renameSegment(@PathVariable("id") int id, @RequestBody RenameSegmentRequest request) {
        try {
            RenameSegmentResponse response = segmentService.renameSegment(id, request.name());
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            log.warn("Rejected segment rename request for segment {}: {}", id, e.getMessage());
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    // FM-19 follow-up: no longer a bare deleteById with zero checks - resets any linked
    // Transaction.segment values to "Undefined" and removes any matching PayeeSegmentRule rows
    // before deleting the Segment row itself. See SegmentService.deleteSegment.
    @DeleteMapping("/segment/{id}")
    public ResponseEntity<?> deleteSegment(@PathVariable("id") Integer id) {
        try {
            segmentService.deleteSegment(id);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/segment/{id}/merge")
    public ResponseEntity<?> mergeSegment(@PathVariable("id") int id, @RequestBody MergeSegmentRequest request) {
        return respond(() -> segmentService.mergeSegment(id, request.targetSegmentId()));
    }

    @PatchMapping("/segment/{id}/set-aside")
    public ResponseEntity<?> setSetAside(@PathVariable("id") int id, @RequestBody SegmentSetAsideRequest request) {
        return respond(() -> segmentService.setSetAside(id, request.setAside()));
    }

    @PatchMapping("/segment/{id}/isa")
    public ResponseEntity<?> setCountsTowardsIsa(@PathVariable("id") int id, @RequestBody SegmentIsaRequest request) {
        return respond(() -> segmentService.setCountsTowardsIsa(id, request.countsTowardsIsa()));
    }

    @PatchMapping("/segment/{id}/archive")
    public ResponseEntity<?> setArchived(@PathVariable("id") int id, @RequestBody ArchiveSegmentRequest request) {
        return respond(() -> segmentService.setArchived(id, request.archived()));
    }

    @PostMapping("/groups")
    public ResponseEntity<?> createGroup(@RequestBody SegmentGroupRequest request) {
        try {
            return new ResponseEntity<>(segmentService.createGroup(request.name()), HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PatchMapping("/groups/{id}")
    public ResponseEntity<?> renameGroup(@PathVariable("id") int id, @RequestBody SegmentGroupRequest request) {
        return respond(() -> segmentService.renameGroup(id, request.name()));
    }

    @PostMapping("/groups/{id}/move")
    public ResponseEntity<?> moveGroup(@PathVariable("id") int id, @RequestBody MoveSegmentGroupRequest request) {
        return respond(() -> segmentService.moveGroup(id, request.direction()));
    }

    @DeleteMapping("/groups/{id}")
    public ResponseEntity<?> deleteGroup(@PathVariable("id") int id) {
        try {
            segmentService.deleteGroup(id);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    private interface SegmentAction {
        Object run() throws FileNotFoundException;
    }

    // 200 with the result, 400 with the reason for invalid input, 404 for an unknown id.
    private ResponseEntity<?> respond(SegmentAction action) {
        try {
            return new ResponseEntity<>(action.run(), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }
}
