package com.controller;

import com.dto.response.MonthlyDashboardResponse;
import com.service.DashboardService;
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

    // month is yyyy-MM; this month when left out.
    @GetMapping
    public ResponseEntity<MonthlyDashboardResponse> getMonth(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return new ResponseEntity<>(dashboardService.getMonth(month == null ? YearMonth.now() : month), HttpStatus.OK);
    }
}
