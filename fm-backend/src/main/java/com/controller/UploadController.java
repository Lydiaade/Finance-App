package com.controller;

import com.dto.request.ImportDuplicateRequest;
import com.dto.response.FileInfoResponse;
import com.dto.response.UploadResultResponse;
import com.exceptions.ColumnMatchNeededException;
import com.exceptions.InvalidCsvFileException;
import com.service.UploadService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;

@CrossOrigin(origins = "http://localhost:3000")
@RestController
@RequestMapping("/uploads")
public class UploadController {

    private static final Logger log = LoggerFactory.getLogger(UploadController.class);

    @Autowired
    private UploadService uploadService;

    @GetMapping
    public ResponseEntity<List<FileInfoResponse>> getUploads() {
        return new ResponseEntity<>(uploadService.getAllUploads(), HttpStatus.OK);
    }

    @PostMapping("/upload")
    // replaces is a past import of the same account that this file takes the place of.
    public ResponseEntity<?> uploadTransactions(@RequestParam("file") MultipartFile file, @RequestParam("bankAccount") int bankAccountId,
                                                @RequestParam(value = "replaces", required = false) Long replaces) {
        try {
            UploadResultResponse response = uploadService.saveFile(file, bankAccountId, replaces);
            return new ResponseEntity<>(response, HttpStatus.ACCEPTED);
        } catch (ColumnMatchNeededException e) {
            return new ResponseEntity<>(e.getLayout(), HttpStatus.CONFLICT);
        } catch (InvalidCsvFileException e) {
            log.warn("Upload rejected - invalid file for accountId={}: {}", bankAccountId, e.getMessage());
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        } catch (IllegalArgumentException e) {
            log.warn("Upload rejected - account mismatch for accountId={}", bankAccountId);
            return new ResponseEntity<>(e.getMessage(), HttpStatus.UNPROCESSABLE_ENTITY);
        } catch (Exception e) {
            log.error("Upload failed for accountId={}", bankAccountId, e);
            return new ResponseEntity<>("Upload failed. Please try again.", HttpStatus.BAD_REQUEST);
        }
    }

    // The file's columns, an example row and the match to start from, without importing it.
    @PostMapping("/layout")
    public ResponseEntity<?> describeFile(@RequestParam("file") MultipartFile file, @RequestParam("bankAccount") int bankAccountId) {
        try {
            return new ResponseEntity<>(uploadService.describeFile(file, bankAccountId), HttpStatus.OK);
        } catch (InvalidCsvFileException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        } catch (IOException e) {
            return new ResponseEntity<>("The file couldn't be read. Please try again.", HttpStatus.BAD_REQUEST);
        }
    }

    @PostMapping("/upload/{id}/transactions")
    public ResponseEntity<?> importDuplicate(@PathVariable("id") long id, @RequestBody ImportDuplicateRequest request) {
        try {
            return new ResponseEntity<>(uploadService.importDuplicate(id, request), HttpStatus.CREATED);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping("/upload/{id}")
    public ResponseEntity<?> getUpload(@PathVariable("id") long id) {
        try {
            return new ResponseEntity<>(uploadService.getFile(id), HttpStatus.OK);
        } catch (FileNotFoundException e) {
            return new ResponseEntity<>(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @DeleteMapping("/upload/{id}")
    public ResponseEntity<HttpStatus> deleteUpload(@PathVariable("id") long id) {
        uploadService.deleteFile(id);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

}
