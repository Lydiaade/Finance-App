package com.service;

import com.dto.BankAccount;
import com.dto.ColumnMatch;
import com.dto.FileUpload;
import com.dto.Transaction;
import com.dto.request.ImportDuplicateRequest;
import com.dto.response.DuplicateRowResponse;
import com.dto.response.FileInfoResponse;
import com.dto.response.FileLayoutResponse;
import com.dto.response.UploadResultResponse;
import com.exceptions.ColumnMatchNeededException;
import com.exceptions.InvalidCsvFileException;
import com.helper.CSVHelper;
import com.helper.CsvParseResult;
import com.helper.FileLayout;
import com.repository.AccountRepository;
import com.repository.FileUploadRepository;
import com.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

@Service
public class UploadService {
    @Autowired
    private ColumnMatchService columnMatchService;

    @Autowired
    private TransferService transferService;

    @Autowired
    private FileUploadRepository fileUploadRepository;

    @Autowired
    private CSVHelper csvHelper;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    public FileLayoutResponse describeFile(MultipartFile file, int bankAccountId) throws IOException, InvalidCsvFileException {
        BankAccount bankAccount = accountRepository.findById(bankAccountId)
                .orElseThrow(() -> new FileNotFoundException("This bank account does not exist"));
        return columnMatchService.describe(bankAccount, csvHelper.readLayout(new String(file.getBytes(), StandardCharsets.UTF_8)));
    }

    // A file in a layout the account has no match for isn't imported: the caller gets its layout
    // so the columns can be matched first.
    // A row is a likely duplicate when the account already has a transaction with the same date,
    // amount, payee and memo. Matching is by count, so two identical rows in one file are both
    // saved the first time, and re-importing the file saves neither.
    // Replacing a past import (its columns were wrong) removes it first, so its rows aren't taken
    // for duplicates. Any failure rolls the removal back, so the past import is never lost.
    @Transactional(rollbackFor = Exception.class)
    public UploadResultResponse saveFile(MultipartFile file, int bankAccountId, Long replaces) throws IOException, InvalidCsvFileException, ColumnMatchNeededException {
        BankAccount bankAccount = accountRepository.findById(bankAccountId)
                .orElseThrow(() -> new FileNotFoundException("This bank account does not exist"));
        if (replaces != null) {
            FileUpload replaced = getFile(replaces);
            if (replaced.getBankAccount() == null || replaced.getBankAccount().getId() != bankAccountId) {
                throw new IllegalArgumentException("That import is for a different account");
            }
            deleteFile(replaces);
            fileUploadRepository.flush();
        }
        String content = new String(file.getBytes(), StandardCharsets.UTF_8);
        FileLayout layout = csvHelper.readLayout(content);
        ColumnMatch match = columnMatchService.matchFor(bankAccount, layout)
                .orElseThrow(() -> new ColumnMatchNeededException(columnMatchService.describe(bankAccount, layout)));
        CsvParseResult parsed = csvHelper.parseTransactions(content, bankAccount, match);

        Map<String, Integer> existingCounts = countExistingTransactions(bankAccount, parsed.rows());
        List<Transaction> newTransactions = new ArrayList<>();
        List<DuplicateRowResponse> duplicates = new ArrayList<>();
        // A move you typed in, or the app added, is matched on amount and date instead, because its
        // payee and note won't be the bank's. Each one goes to the nearest row in the file.
        List<Transaction> unmatched = new ArrayList<>();
        Map<Transaction, CsvParseResult.ParsedRow> rowsByTransaction = new IdentityHashMap<>();
        for (CsvParseResult.ParsedRow row : parsed.rows()) {
            Transaction transaction = row.transaction();
            String key = duplicateKey(transaction);
            int remainingMatches = existingCounts.getOrDefault(key, 0);
            if (remainingMatches > 0) {
                existingCounts.put(key, remainingMatches - 1);
                duplicates.add(duplicate(row, null));
            } else {
                unmatched.add(transaction);
                rowsByTransaction.put(transaction, row);
            }
        }
        Set<Transaction> knownMoves = transferService.claimKnownSides(bankAccount, unmatched);
        for (Transaction transaction : unmatched) {
            if (knownMoves.contains(transaction)) {
                duplicates.add(duplicate(rowsByTransaction.get(transaction), "Matches a move between your accounts you added"));
            } else {
                newTransactions.add(transaction);
            }
        }
        duplicates.sort(Comparator.comparingInt(DuplicateRowResponse::rowNumber));

        FileUpload fileUpload = new FileUpload(file.getOriginalFilename(), bankAccount);
        for (Transaction transaction : newTransactions) {
            transaction.setFileUpload(fileUpload);
        }
        fileUpload.setTransactions(newTransactions);
        fileUpload.setFailedTransactions(parsed.skippedRows().size() + duplicates.size());
        fileUploadRepository.save(fileUpload);
        transferService.connectImported(newTransactions);
        transferService.linkClearMoves();
        columnMatchService.saveIfNew(match);

        return new UploadResultResponse(fileUpload.fileInfoResponseMapper(), duplicates, parsed.skippedRows());
    }

    @Transactional
    public FileInfoResponse importDuplicate(long uploadId, ImportDuplicateRequest request) throws FileNotFoundException {
        if (request.date() == null || request.amount() == null || request.paid_to() == null || request.paid_to().isBlank()) {
            throw new IllegalArgumentException("Date, amount and payee are required");
        }
        FileUpload fileUpload = getFile(uploadId);
        Transaction transaction = new Transaction(request.date(), fileUpload.getBankAccount(), request.amount(),
                request.category(), request.paid_to(), request.memo() == null ? "" : request.memo());
        csvHelper.applyPayeeRule(transaction);
        fileUpload.addTransaction(transaction);
        // Saved first, so this is the instance linked to its other side (merging the upload would
        // save a copy).
        transactionRepository.save(transaction);
        fileUploadRepository.save(fileUpload);
        transferService.connectImported(List.of(transaction));
        return fileUpload.fileInfoResponseMapper();
    }

    public List<FileInfoResponse> getAllUploads() {
        return fileUploadRepository.getUploadCondensedData();
    }


    // Undoing an import unlinks its moves first (see TransferService.beforeDeleting).
    @Transactional
    public void deleteFile(long id) {
        fileUploadRepository.findById(id).ifPresent(upload -> {
            transferService.beforeDeleting(upload.getTransactions());
            fileUploadRepository.delete(upload);
        });
    }

    public FileUpload getFile(long id) throws FileNotFoundException {
        Optional<FileUpload> upload = fileUploadRepository.findById(id);
        if (upload.isEmpty()) {
            throw new FileNotFoundException("This id does not exist");
        }
        return upload.get();
    }

    private Map<String, Integer> countExistingTransactions(BankAccount bankAccount, List<CsvParseResult.ParsedRow> rows) {
        Map<String, Integer> counts = new HashMap<>();
        if (rows.isEmpty()) {
            return counts;
        }
        LocalDate earliest = rows.get(0).transaction().getDate();
        LocalDate latest = earliest;
        for (CsvParseResult.ParsedRow row : rows) {
            LocalDate date = row.transaction().getDate();
            if (date.isBefore(earliest)) {
                earliest = date;
            }
            if (date.isAfter(latest)) {
                latest = date;
            }
        }
        for (Transaction existing : transactionRepository.findAllByAccount_IdAndDateBetween(bankAccount.getId(), earliest, latest)) {
            counts.merge(duplicateKey(existing), 1, Integer::sum);
        }
        return counts;
    }

    private DuplicateRowResponse duplicate(CsvParseResult.ParsedRow row, String reason) {
        Transaction transaction = row.transaction();
        return new DuplicateRowResponse(row.rowNumber(), transaction.getDate(), transaction.getAmount(),
                transaction.getCategory(), transaction.getPaid_to(), transaction.getMemo(), reason);
    }

    private String duplicateKey(Transaction transaction) {
        return transaction.getDate() + "|"
                + transaction.getAmount().stripTrailingZeros().toPlainString() + "|"
                + Objects.toString(transaction.getPaid_to(), "") + "|"
                + Objects.toString(transaction.getMemo(), "");
    }
}
