package com.controller;

import com.dto.request.NewPayeeRuleRequest;
import com.dto.response.PayeeRuleResponse;
import com.service.PayeeRuleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.FileNotFoundException;
import java.util.List;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/payee-rules")
public class PayeeRuleController {

    @Autowired
    private PayeeRuleService payeeRuleService;

    @GetMapping
    public ResponseEntity<List<PayeeRuleResponse>> getContainsRules() {
        return new ResponseEntity<>(payeeRuleService.getContainsRules(), HttpStatus.OK);
    }

    @GetMapping("/preview")
    public ResponseEntity<?> previewContainsRule(@RequestParam("pattern") String pattern) {
        try {
            return new ResponseEntity<>(payeeRuleService.previewContainsRule(pattern), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PostMapping
    public ResponseEntity<?> createContainsRule(@RequestBody NewPayeeRuleRequest request) {
        try {
            return new ResponseEntity<>(payeeRuleService.createContainsRule(request), HttpStatus.CREATED);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteContainsRule(@PathVariable("id") int id) {
        try {
            payeeRuleService.deleteContainsRule(id);
            return new ResponseEntity<>(HttpStatus.NO_CONTENT);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }
}
