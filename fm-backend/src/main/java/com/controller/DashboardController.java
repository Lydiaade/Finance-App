package com.controller;

import com.dto.response.MonthDifferencesResponse;
import com.dto.response.MonthlyDashboardResponse;
import com.dto.response.YearDashboardResponse;
import com.service.DashboardService;
import com.service.MonthInsightsService;
import com.service.YearService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/dashboard")
public class DashboardController {

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private MonthInsightsService monthInsightsService;

    @Autowired
    private YearService yearService;

    // month is yyyy-MM; this month when left out.
    @GetMapping
    public ResponseEntity<MonthlyDashboardResponse> getMonth(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return new ResponseEntity<>(dashboardService.getMonth(month == null ? YearMonth.now() : month), HttpStatus.OK);
    }

    @GetMapping("/differences")
    public ResponseEntity<MonthDifferencesResponse> getDifferences(
            @RequestParam("month") @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return new ResponseEntity<>(monthInsightsService.getDifferences(month), HttpStatus.OK);
    }

    // Twelve months from start: balances, totals and spending (see YearService).
    @GetMapping("/year")
    public ResponseEntity<YearDashboardResponse> getYear(@RequestParam("start") @DateTimeFormat(pattern = "yyyy-MM") YearMonth start) {
        return new ResponseEntity<>(yearService.getYear(start), HttpStatus.OK);
    }

    @GetMapping("/payees")
    public ResponseEntity<?> getPayees(@RequestParam("month") @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                                       @RequestParam("segment") String segment) {
        try {
            return new ResponseEntity<>(monthInsightsService.getPayees(month, segment), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }
}
