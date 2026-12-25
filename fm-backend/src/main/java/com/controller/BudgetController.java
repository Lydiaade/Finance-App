package com.controller;

import com.dto.request.SaveBudgetsRequest;
import com.dto.request.SetBudgetRequest;
import com.dto.response.BudgetPlanResponse;
import com.dto.response.BudgetResponse;
import com.service.BudgetPlanService;
import com.service.BudgetService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.FileNotFoundException;
import java.time.YearMonth;
import java.util.List;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/budgets")
public class BudgetController {

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private BudgetPlanService budgetPlanService;

    // month is yyyy-MM, the month the budgets start from; this month when left out.
    @GetMapping("/plan")
    public ResponseEntity<BudgetPlanResponse> getPlan(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return new ResponseEntity<>(budgetPlanService.getPlan(month == null ? YearMonth.now() : month), HttpStatus.OK);
    }

    @PutMapping
    public ResponseEntity<?> saveBudgets(@RequestBody SaveBudgetsRequest request) {
        try {
            budgetPlanService.save(request);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping
    public ResponseEntity<List<BudgetResponse>> getBudgets() {
        return new ResponseEntity<>(budgetService.getBudgets(), HttpStatus.OK);
    }

    @PutMapping("/segment/{segmentId}")
    public ResponseEntity<?> setBudget(@PathVariable("segmentId") int segmentId, @RequestBody SetBudgetRequest request) {
        try {
            return new ResponseEntity<>(budgetService.setBudget(segmentId, request), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @DeleteMapping("/segment/{segmentId}")
    public ResponseEntity<HttpStatus> deleteBudgets(@PathVariable("segmentId") int segmentId) {
        budgetService.deleteBudgets(segmentId);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }
}
