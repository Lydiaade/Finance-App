package com.helper;

import com.dto.BankAccount;
import com.dto.PayeeSegmentRule;
import com.dto.Transaction;
import com.dto.response.SkippedRowResponse;
import com.exceptions.InvalidCsvFileException;
import com.exceptions.UnsuccessfulTransactionRetrieval;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.PayeeTypeRuleRepository;
import com.repository.SegmentRepository;
import com.service.SegmentTypeRule;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;

@Service
public class CSVHelper {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final List<String> REQUIRED_COLUMNS = List.of("Date", "Account", "Amount", "Memo");
    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setAllowMissingColumnNames(true)
            .build();

    @Autowired
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Autowired
    private PayeeTypeRuleRepository payeeTypeRuleRepository;

    @Autowired
    private SegmentRepository segmentRepository;

    public CsvParseResult parseTransactions(MultipartFile file, BankAccount bankAccount) throws IOException, InvalidCsvFileException {
        return parseTransactions(new String(file.getBytes(), StandardCharsets.UTF_8), bankAccount);
    }

    // Columns are found by header name, so the column order in the file doesn't matter. A row
    // for a different account rejects the whole file; any other bad row is skipped with a reason.
    public CsvParseResult parseTransactions(String content, BankAccount bankAccount) throws IOException, InvalidCsvFileException {
        if (content.startsWith("﻿")) {
            content = content.substring(1);
        }
        List<CsvParseResult.ParsedRow> rows = new ArrayList<>();
        List<SkippedRowResponse> skippedRows = new ArrayList<>();

        CSVParser parser = openParser(content);
        try (parser) {
            Map<String, String> columns = findColumns(parser.getHeaderNames());
            // Row numbers match the file opened in a spreadsheet, where the header is row 1.
            int rowNumber = 1;
            for (CSVRecord record : parser) {
                rowNumber++;
                if (isBlank(record)) {
                    continue;
                }
                try {
                    rows.add(new CsvParseResult.ParsedRow(rowNumber, toTransaction(record, columns, bankAccount, rowNumber)));
                } catch (UnsuccessfulTransactionRetrieval e) {
                    skippedRows.add(new SkippedRowResponse(rowNumber, e.getMessage()));
                }
            }
        } catch (UncheckedIOException | IllegalStateException e) {
            throw new InvalidCsvFileException("The file couldn't be read as a CSV. Check it hasn't been edited or saved in another format.");
        }

        if (rows.isEmpty() && skippedRows.isEmpty()) {
            throw new InvalidCsvFileException("The file has no transactions.");
        }
        return new CsvParseResult(rows, skippedRows);
    }

    private CSVParser openParser(String content) throws IOException, InvalidCsvFileException {
        try {
            return CSVParser.parse(content, FORMAT);
        } catch (IllegalArgumentException | UncheckedIOException e) {
            throw new InvalidCsvFileException("The file's header row couldn't be read.");
        }
    }

    public void applyPayeeRule(Transaction transaction) {
        Optional<PayeeSegmentRule> rule = PayeeRuleMatcher.findSegmentRule(payeeSegmentRuleRepository, transaction.getPaid_to());
        rule.ifPresent(payeeSegmentRule -> transaction.setSegment(payeeSegmentRule.getSegment()));
        rule.flatMap(payeeSegmentRule -> segmentRepository.findAllByNameIgnoreCaseOrderByIdAsc(payeeSegmentRule.getSegment()).stream().findFirst())
                .ifPresent(segment -> SegmentTypeRule.apply(transaction, null, segment));
        payeeTypeRuleRepository.findByPaidTo(transaction.getPaid_to())
                .ifPresent(typeRule -> transaction.setType(typeRule.getType()));
    }

    private Map<String, String> findColumns(List<String> headerNames) throws InvalidCsvFileException {
        Map<String, String> columns = new HashMap<>();
        for (String headerName : headerNames) {
            columns.putIfAbsent(headerName.trim().toLowerCase(Locale.ROOT), headerName);
        }
        List<String> missing = new ArrayList<>();
        for (String required : REQUIRED_COLUMNS) {
            if (!columns.containsKey(required.toLowerCase(Locale.ROOT))) {
                missing.add(required);
            }
        }
        if (!missing.isEmpty()) {
            throw new InvalidCsvFileException("The file is missing these columns: " + String.join(", ", missing) + ".");
        }
        return columns;
    }

    private Transaction toTransaction(CSVRecord record, Map<String, String> columns, BankAccount bankAccount, int rowNumber) throws UnsuccessfulTransactionRetrieval {
        LocalDate date = parseDate(value(record, columns, "Date"));
        verifyBankAccount(value(record, columns, "Account"), bankAccount, rowNumber);
        BigDecimal amount = parseAmount(value(record, columns, "Amount"));
        String category = value(record, columns, "Subcategory");

        List<String> details = splitDetails(value(record, columns, "Memo"));
        if (details.isEmpty()) {
            throw new UnsuccessfulTransactionRetrieval("Missing payee");
        }
        String paidTo = details.get(0);
        String memo = String.join(" ", details.subList(1, details.size()));

        Transaction transaction = new Transaction(date, bankAccount, amount, category, paidTo, memo);
        applyPayeeRule(transaction);
        return transaction;
    }

    private LocalDate parseDate(String date) throws UnsuccessfulTransactionRetrieval {
        if (date.isEmpty()) {
            throw new UnsuccessfulTransactionRetrieval("Missing date");
        }
        try {
            return LocalDate.parse(date, DATE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new UnsuccessfulTransactionRetrieval("Invalid date '" + date + "', expected dd/mm/yyyy");
        }
    }

    private BigDecimal parseAmount(String amount) throws UnsuccessfulTransactionRetrieval {
        if (amount.isEmpty()) {
            throw new UnsuccessfulTransactionRetrieval("Missing amount");
        }
        try {
            return new BigDecimal(amount);
        } catch (NumberFormatException e) {
            throw new UnsuccessfulTransactionRetrieval("Invalid amount '" + amount + "'");
        }
    }

    private void verifyBankAccount(String accountCell, BankAccount bankAccount, int rowNumber) throws UnsuccessfulTransactionRetrieval {
        String[] accountDetails = accountCell.split("\\s+");
        if (accountDetails.length != 2) {
            throw new UnsuccessfulTransactionRetrieval("Account should be a sort code and account number");
        }
        // An account saved without a sort code or account number isn't checked against that part.
        String sortCode = normalise(bankAccount.getSortCode());
        String accountNumber = normalise(bankAccount.getAccountNumber());
        boolean sortCodeMatches = sortCode.isEmpty() || normalise(accountDetails[0]).equals(sortCode);
        boolean accountNumberMatches = accountNumber.isEmpty() || normalise(accountDetails[1]).equals(accountNumber);
        if (!sortCodeMatches || !accountNumberMatches) {
            throw new IllegalArgumentException("Row " + rowNumber + " is for a different account than the one selected.");
        }
    }

    // Barclays puts the payee and the memo in one column, separated by tabs.
    private List<String> splitDetails(String details) {
        List<String> parts = new ArrayList<>();
        for (String part : details.split("\t")) {
            if (!part.isBlank()) {
                parts.add(part.trim());
            }
        }
        return parts;
    }

    private String value(CSVRecord record, Map<String, String> columns, String column) {
        String headerName = columns.get(column.toLowerCase(Locale.ROOT));
        if (headerName == null || !record.isSet(headerName)) {
            return "";
        }
        return record.get(headerName).trim();
    }

    private boolean isBlank(CSVRecord record) {
        for (String value : record) {
            if (!value.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private String normalise(String value) {
        return value == null ? "" : value.replaceAll("[\\s-]", "");
    }
}
