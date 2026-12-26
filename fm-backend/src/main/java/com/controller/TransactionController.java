package com.controller;

import com.dto.Transaction;
import com.dto.request.NewMoveRequest;
import com.dto.request.NewTransactionRequest;
import com.dto.request.SetTransferAccountRequest;
import com.dto.request.TransferPairRequest;
import com.dto.request.UpdateTransactionSegmentRequest;
import com.dto.request.UpdateTransactionTypeRequest;
import com.dto.response.LinkedMovesResponse;
import com.dto.response.SegmentPreviewResponse;
import com.dto.response.TransactionResponse;
import com.dto.response.TransferSuggestionResponse;
import com.dto.response.UpdateTransactionSegmentResponse;
import com.service.TransactionService;
import com.service.TransferService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.FileNotFoundException;
import java.time.YearMonth;
import java.util.List;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/transactions")
public class TransactionController {

    private static final Logger log = LoggerFactory.getLogger(TransactionController.class);

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private TransferService transferService;

    @GetMapping
    public ResponseEntity<List<Transaction>> getTransactions() {
        return new ResponseEntity<>(transactionService.getAllTransactions(), HttpStatus.OK);
    }

    // month is yyyy-MM. Every filter is optional.
    @GetMapping("/search")
    public ResponseEntity<?> searchTransactions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @RequestParam(required = false) Integer accountId,
            @RequestParam(required = false) String segment,
            @RequestParam(required = false) Boolean uncategorised) {
        try {
            return new ResponseEntity<>(
                    transactionService.searchTransactions(page, size, search, month, accountId, segment, uncategorised),
                    HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    // Money moved between two of your accounts: both sides, linked.
    @PostMapping("/move")
    public ResponseEntity<?> createMove(@RequestBody NewMoveRequest request) {
        return respond(() -> transferService.createMove(request), HttpStatus.CREATED);
    }

    // Makes one transaction a move to or from another account; accountId null undoes that.
    @PutMapping("/transaction/{id}/move")
    public ResponseEntity<?> setTransferAccount(@PathVariable("id") int id, @RequestBody SetTransferAccountRequest request) {
        return respond(() -> transferService.setTransferAccount(id, request), HttpStatus.OK);
    }

    @GetMapping("/moves/suggestions")
    public ResponseEntity<List<TransferSuggestionResponse>> getMoveSuggestions() {
        return new ResponseEntity<>(transferService.getSuggestions(), HttpStatus.OK);
    }

    @PostMapping("/moves/link")
    public ResponseEntity<?> linkMove(@RequestBody TransferPairRequest request) {
        return respond(() -> transferService.linkPair(request), HttpStatus.OK);
    }

    // Links every clear match between accounts, including in transactions imported before.
    @PostMapping("/moves/link-clear")
    public ResponseEntity<LinkedMovesResponse> linkClearMoves() {
        return new ResponseEntity<>(new LinkedMovesResponse(transferService.linkClearMoves()), HttpStatus.OK);
    }

    @PostMapping("/moves/dismiss")
    public ResponseEntity<?> dismissMove(@RequestBody TransferPairRequest request) {
        return respond(() -> {
            transferService.dismissPair(request);
            return null;
        }, HttpStatus.NO_CONTENT);
    }

    private interface TransferAction {
        Object run() throws FileNotFoundException;
    }

    private ResponseEntity<?> respond(TransferAction action, HttpStatus success) {
        try {
            return new ResponseEntity<>(action.run(), success);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/transaction")
    public ResponseEntity<?> addTransaction(@RequestBody NewTransactionRequest request) {
        try {
            TransactionResponse response = transactionService.addManualTransaction(request);
            return new ResponseEntity<>(response, HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            log.warn("Rejected new transaction request: {}", e.getMessage());
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @DeleteMapping("/transaction/{id}")
    public ResponseEntity<HttpStatus> deleteTransaction(@PathVariable("id") Integer id) {
        transactionService.deleteTransaction(id);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    // FM-19 AC-4: read-only preview, no side effects - safe to call before the user confirms
    // anything (e.g. on every inline-edit selection change).
    @GetMapping("/transaction/{id}/segment-preview")
    public ResponseEntity<?> previewSegmentChange(
            @PathVariable("id") int id,
            @RequestParam("segment") String segment) {
        try {
            SegmentPreviewResponse response = transactionService.previewSegmentChange(id);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    // FM-19 AC-5: commits the segment edit - always updates the target transaction and the
    // paid_to -> segment rule; only bulk-renames other matching transactions if
    // applyToExisting is true.
    @PatchMapping("/transaction/{id}/segment")
    public ResponseEntity<?> updateTransactionSegment(
            @PathVariable("id") int id,
            @RequestBody UpdateTransactionSegmentRequest request) {
        try {
            UpdateTransactionSegmentResponse response = transactionService.updateTransactionSegment(id, request);
            return new ResponseEntity<>(response, HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            log.warn("Rejected segment update request for transaction {}: {}", id, e.getMessage());
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    // How many other transactions share this payee, so the UI can offer to change their type too.
    @GetMapping("/transaction/{id}/type-preview")
    public ResponseEntity<?> previewTypeChange(@PathVariable("id") int id) {
        try {
            return new ResponseEntity<>(transactionService.previewTypeChange(id), HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PatchMapping("/transaction/{id}/type")
    public ResponseEntity<?> updateTransactionType(
            @PathVariable("id") int id,
            @RequestBody UpdateTransactionTypeRequest request) {
        try {
            return new ResponseEntity<>(transactionService.updateTransactionType(id, request), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }
}
