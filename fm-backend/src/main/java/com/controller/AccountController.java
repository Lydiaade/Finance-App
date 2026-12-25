package com.controller;

import com.dto.*;
import com.dto.request.NewBankAccountRequest;
import com.dto.request.UpdateAccountBalanceRequest;
import com.dto.request.ColumnMatchRequest;
import com.dto.request.RecordBalanceRequest;
import com.dto.response.NetWorthResponse;
import com.dto.request.UpdateAccountRequest;
import com.dto.response.AccountSummaryResponse;
import com.service.AccountService;
import com.service.ColumnMatchService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.FileNotFoundException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Currency;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/accounts")
public class AccountController {

    @Autowired
    private AccountService accountService;

    @Autowired
    private ColumnMatchService columnMatchService;

    @GetMapping
    public ResponseEntity<List<BankAccount>> getAccounts() {
        return new ResponseEntity<>(accountService.getAllAccounts(), HttpStatus.OK);
    }

    @GetMapping("/net-worth")
    public ResponseEntity<NetWorthResponse> getNetWorth() {
        return new ResponseEntity<>(accountService.getNetWorth(), HttpStatus.OK);
    }

    @GetMapping("/account/{id}/balances")
    public ResponseEntity<?> getBalanceHistory(@PathVariable("id") int id) {
        try {
            return new ResponseEntity<>(accountService.getBalanceHistory(id), HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/account/{id}/balances")
    public ResponseEntity<?> recordBalance(@PathVariable("id") int id, @RequestBody RecordBalanceRequest request) {
        try {
            return new ResponseEntity<>(accountService.recordBalance(id, request), HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @DeleteMapping("/account/{id}/balances/{balanceId}")
    public ResponseEntity<?> deleteBalance(@PathVariable("id") int id, @PathVariable("balanceId") int balanceId) {
        try {
            accountService.deleteBalance(id, balanceId);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/summary")
    public ResponseEntity<List<AccountSummaryResponse>> getAccountSummaries() {
        return new ResponseEntity<>(accountService.getAccountSummaries(), HttpStatus.OK);
    }

    // month is yyyy-MM.
    @GetMapping("/account/{id}/month")
    public ResponseEntity<?> getAccountMonth(@PathVariable("id") int id,
                                             @RequestParam("month") @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        try {
            return new ResponseEntity<>(accountService.getAccountMonth(id, month), HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    // 204 when the account has no column match yet.
    @GetMapping("/account/{id}/column-match")
    public ResponseEntity<?> getColumnMatch(@PathVariable("id") int id) {
        try {
            accountService.getAccount(id);
            return columnMatchService.getMatch(id)
                    .<ResponseEntity<?>>map(match -> new ResponseEntity<>(match, HttpStatus.OK))
                    .orElseGet(() -> new ResponseEntity<>(HttpStatus.NO_CONTENT));
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PutMapping("/account/{id}/column-match")
    public ResponseEntity<?> saveColumnMatch(@PathVariable("id") int id, @RequestBody ColumnMatchRequest request) {
        try {
            return new ResponseEntity<>(columnMatchService.saveMatch(accountService.getAccount(id), request), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/account/{id}")
    public ResponseEntity<?> getAccount(@PathVariable("id") int id) {
        try {
            return new ResponseEntity<>(accountService.getAccount(id), HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/account/{id}/balance")
    public ResponseEntity<?> getAccountBalance(@PathVariable("id") int id) {
        try {
            return new ResponseEntity<>(accountService.getAccountBalance(id), HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/types")
    public ResponseEntity<EnumSet<BankAccountType>> getAccountTypes() {
        return new ResponseEntity<>(EnumSet.allOf(BankAccountType.class), HttpStatus.OK);
    }

    // Suggestions only: an account's bank can be any name.
    @GetMapping("/banks")
    public ResponseEntity<List<String>> getBankSuggestions() {
        return new ResponseEntity<>(accountService.getBankSuggestions(), HttpStatus.OK);
    }

    @GetMapping("/currencies")
    public ResponseEntity<Set<Currency>> getCurrencies() {
        return new ResponseEntity<>(Currency.getAvailableCurrencies(), HttpStatus.OK);
    }

    // FM-52: startDate/endDate are optional, ISO yyyy-MM-dd (bound via Spring's default LocalDate
    // conversion, same format the manual-add-transaction JSON path already uses). All range
    // validation (both-required, start-after-end, future-date) lives in AccountService per the
    // existing controller-thin/service-holds-logic convention - the controller only translates the
    // service's IllegalArgumentException into a 400, matching TransactionController's pattern for
    // addTransaction/updateTransactionSegment.
    // FM-53: segment is a new optional query param (AC-5). A blank/whitespace-only/absent value
    // means "no segment filter" - that's handled in TransactionSpecifications.hasSegment, not
    // here, so the controller stays thin and passes the raw param straight through.
    @GetMapping("/account/{id}/transactions")
    public ResponseEntity<?> getAccountTransactions(
            @PathVariable("id") int id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String segment) {
        try {
            Page<Transaction> transactions = accountService.getPaginatedAccountTransactions(id, page, size, startDate, endDate, segment);
            return new ResponseEntity<>(transactions, HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping("/account/{id}/transactions/monthly")
    public ResponseEntity<List<MonthlyTransactionTotal>> getAccountAnnualMonthlyTransactions(@PathVariable("id") int id) {
        return new ResponseEntity<>(accountService.getAccountAnnualMonthlyTransactions(id), HttpStatus.OK);
    }

    @PostMapping("/account")
    public ResponseEntity<?> addAccount(@RequestBody NewBankAccountRequest request) {
        try {
            return new ResponseEntity<>(accountService.createAccount(request), HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    // Name, bank, type, sort code, account number and main account.
    @PatchMapping("/account/{id}")
    public ResponseEntity<?> updateAccount(@PathVariable("id") int id, @RequestBody UpdateAccountRequest request) {
        try {
            return new ResponseEntity<>(accountService.updateAccount(id, request), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PatchMapping("/account/{id}/balance")
    public ResponseEntity<?> updateAccountBalance(@PathVariable("id") int id, @RequestBody UpdateAccountBalanceRequest request) {
        try {
            BankAccount account = accountService.updateAccountBalance(id, request.currentBalance(), request.currentBalanceDate());
            return new ResponseEntity<>(account, HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @DeleteMapping("/account/{id}")
    public ResponseEntity<?> deleteAccount(@PathVariable("id") int id) {
        try {
            accountService.deleteAccount(id);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (Exception e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }
}
