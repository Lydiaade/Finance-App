package com.controller;

import com.dto.request.IsaAllowanceRequest;
import com.service.IsaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/isa")
public class IsaController {

    @Autowired
    private IsaService isaService;

    // taxYear is the year the tax year starts in (2026 for 2026/27); this tax year if left out.
    @GetMapping("/allowance")
    public ResponseEntity<?> getAllowance(@RequestParam(value = "taxYear", required = false) Integer taxYear) {
        try {
            return new ResponseEntity<>(isaService.getAllowance(taxYear), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PutMapping("/allowance/{taxYear}")
    public ResponseEntity<?> setAllowance(@PathVariable("taxYear") int taxYear, @RequestBody IsaAllowanceRequest request) {
        try {
            return new ResponseEntity<>(isaService.setAllowance(taxYear, request), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }
}
