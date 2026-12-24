package com.controller;

import com.dto.request.SetBudgetRequest;
import com.dto.response.BudgetResponse;
import com.service.BudgetService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.FileNotFoundException;
import java.util.List;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/budgets")
public class BudgetController {

    @Autowired
    private BudgetService budgetService;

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
