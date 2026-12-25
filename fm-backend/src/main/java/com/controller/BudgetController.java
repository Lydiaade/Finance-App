package com.controller;

import com.dto.request.SaveBudgetsRequest;
import com.dto.response.BudgetPlanResponse;
import com.service.BudgetPlanService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/budgets")
public class BudgetController {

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
}
