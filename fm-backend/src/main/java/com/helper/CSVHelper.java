package com.helper;

import com.dto.BankAccount;
import com.dto.ColumnMatch;
import com.dto.DateFormatOption;
import com.dto.ImportPreset;
import com.dto.PayeeSegmentRule;
import com.dto.Transaction;
import com.dto.TransactionType;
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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
public class CSVHelper {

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

    // The Barclays layout, which every account used before column matching.
    public CsvParseResult parseTransactions(String content, BankAccount bankAccount) throws IOException, InvalidCsvFileException {
        return parseTransactions(content, bankAccount, ColumnMatch.barclays(bankAccount));
    }

    // The file's column names, and the first row's value in each as an example.
    public FileLayout readLayout(String content) throws IOException, InvalidCsvFileException {
        CSVParser parser = openParser(withoutByteOrderMark(content));
        try (parser) {
            List<String> columns = new ArrayList<>();
            for (String header : parser.getHeaderNames()) {
                if (!header.isBlank()) {
                    columns.add(header.trim());
                }
            }
            if (columns.isEmpty()) {
                throw new InvalidCsvFileException("The file's header row couldn't be read.");
            }
            Map<String, String> examples = new LinkedHashMap<>();
            for (CSVRecord record : parser) {
                if (isBlank(record)) {
                    continue;
                }
                for (String header : parser.getHeaderNames()) {
                    if (!header.isBlank() && record.isSet(header)) {
                        examples.put(header.trim(), record.get(header).trim());
                    }
                }
                break;
            }
            return new FileLayout(columns, examples);
        } catch (UncheckedIOException | IllegalStateException e) {
            throw new InvalidCsvFileException("The file couldn't be read as a CSV. Check it hasn't been edited or saved in another format.");
        }
    }

    // Columns are found by name using the match, so their order doesn't matter. A row for a
    // different account rejects the whole file; any other bad row is skipped with a reason.
    public CsvParseResult parseTransactions(String content, BankAccount bankAccount, ColumnMatch match) throws IOException, InvalidCsvFileException {
        List<CsvParseResult.ParsedRow> rows = new ArrayList<>();
        List<SkippedRowResponse> skippedRows = new ArrayList<>();

        CSVParser parser = openParser(withoutByteOrderMark(content));
        try (parser) {
            Map<String, String> columns = findColumns(parser.getHeaderNames(), match);
            // Row numbers match the file opened in a spreadsheet, where the header is row 1.
            int rowNumber = 1;
            for (CSVRecord record : parser) {
                rowNumber++;
                if (isBlank(record)) {
                    continue;
                }
                try {
                    rows.add(new CsvParseResult.ParsedRow(rowNumber, toTransaction(record, columns, match, bankAccount, rowNumber)));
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

    // The columns a file must have for this match. Note and kind of payment are optional.
    public static List<String> requiredColumns(ColumnMatch match) {
        List<String> required = new ArrayList<>();
        // Only Barclays files must have their account column; other files are checked when they have one.
        String accountColumn = match.getPreset() == ImportPreset.BARCLAYS ? match.getAccountColumn() : null;
        for (String column : Arrays.asList(match.getDateColumn(), accountColumn, match.getAmountColumn(),
                match.getMoneyInColumn(), match.getMoneyOutColumn(), match.getPayeeColumn())) {
            if (column != null && !column.isBlank()) {
                required.add(column);
            }
        }
        return required;
    }

    private String withoutByteOrderMark(String content) {
        return content.startsWith("\uFEFF") ? content.substring(1) : content;
    }

    private CSVParser openParser(String content) throws IOException, InvalidCsvFileException {
        try {
            return CSVParser.parse(content, FORMAT);
        } catch (IllegalArgumentException | UncheckedIOException e) {
            throw new InvalidCsvFileException("The file's header row couldn't be read.");
        }
    }

    // A rule gives the payee a segment, or makes its payments moves to one of your accounts.
    public void applyPayeeRule(Transaction transaction) {
        Optional<PayeeSegmentRule> rule = PayeeRuleMatcher.findSegmentRule(payeeSegmentRuleRepository, transaction.getPaid_to());
        Optional<BankAccount> moveTo = rule.map(PayeeSegmentRule::getTransferAccount)
                .filter(account -> transaction.getAccount() == null || account.getId() != transaction.getAccount().getId());
        if (moveTo.isPresent()) {
            transaction.setTransferAccount(moveTo.get());
            transaction.setType(TransactionType.TRANSFER);
            return;
        }
        rule.ifPresent(payeeSegmentRule -> transaction.setSegment(payeeSegmentRule.getSegment()));
        rule.flatMap(payeeSegmentRule -> segmentRepository.findAllByNameIgnoreCaseOrderByIdAsc(payeeSegmentRule.getSegment()).stream().findFirst())
                .ifPresent(segment -> SegmentTypeRule.apply(transaction, null, segment));
        payeeTypeRuleRepository.findByPaidTo(transaction.getPaid_to())
                .ifPresent(typeRule -> transaction.setType(typeRule.getType()));
    }

    private Map<String, String> findColumns(List<String> headerNames, ColumnMatch match) throws InvalidCsvFileException {
        Map<String, String> columns = new HashMap<>();
        for (String headerName : headerNames) {
            columns.putIfAbsent(headerName.trim().toLowerCase(Locale.ROOT), headerName);
        }
        List<String> missing = new ArrayList<>();
        for (String required : requiredColumns(match)) {
            if (!columns.containsKey(required.trim().toLowerCase(Locale.ROOT))) {
                missing.add(required);
            }
        }
        if (!missing.isEmpty()) {
            throw new InvalidCsvFileException("The file is missing these columns: " + String.join(", ", missing) + ".");
        }
        return columns;
    }

    private Transaction toTransaction(CSVRecord record, Map<String, String> columns, ColumnMatch match,
                                      BankAccount bankAccount, int rowNumber) throws UnsuccessfulTransactionRetrieval {
        boolean barclays = match.getPreset() == ImportPreset.BARCLAYS;
        LocalDate date = parseDate(value(record, columns, match.getDateColumn()), match.getDateFormat());
        if (match.getAccountColumn() != null) {
            String accountCell = value(record, columns, match.getAccountColumn());
            if (barclays) {
                verifyBarclaysAccount(accountCell, bankAccount, rowNumber);
            } else {
                verifyAccountNumber(accountCell, bankAccount, rowNumber);
            }
        }
        BigDecimal amount = amountOf(record, columns, match);
        String category = value(record, columns, match.getCategoryColumn());

        List<String> details = barclays
                ? splitDetails(value(record, columns, match.getPayeeColumn()))
                : new ArrayList<>(List.of(value(record, columns, match.getPayeeColumn())));
        details.removeIf(String::isBlank);
        if (details.isEmpty()) {
            throw new UnsuccessfulTransactionRetrieval("Missing payee");
        }
        String note = value(record, columns, match.getNoteColumn());
        if (!note.isEmpty()) {
            details.add(note);
        }
        String paidTo = details.get(0);
        String memo = String.join(" ", details.subList(1, details.size()));

        Transaction transaction = new Transaction(date, bankAccount, amount, category, paidTo, memo);
        applyPayeeRule(transaction);
        return transaction;
    }

    // One amount column (flipped when the file shows purchases as positive), or separate money in
    // and money out columns, where either may be blank on a row.
    private BigDecimal amountOf(CSVRecord record, Map<String, String> columns, ColumnMatch match) throws UnsuccessfulTransactionRetrieval {
        if (match.getAmountColumn() != null) {
            BigDecimal amount = parseAmount(value(record, columns, match.getAmountColumn()));
            return match.isPurchasesPositive() ? amount.negate() : amount;
        }
        String moneyIn = value(record, columns, match.getMoneyInColumn());
        String moneyOut = value(record, columns, match.getMoneyOutColumn());
        if (moneyIn.isEmpty() && moneyOut.isEmpty()) {
            throw new UnsuccessfulTransactionRetrieval("Missing amount");
        }
        BigDecimal in = moneyIn.isEmpty() ? BigDecimal.ZERO : parseAmount(moneyIn).abs();
        BigDecimal out = moneyOut.isEmpty() ? BigDecimal.ZERO : parseAmount(moneyOut).abs();
        return in.subtract(out);
    }

    private LocalDate parseDate(String date, DateFormatOption format) throws UnsuccessfulTransactionRetrieval {
        if (date.isEmpty()) {
            throw new UnsuccessfulTransactionRetrieval("Missing date");
        }
        String cleaned = date;
        if (format.isNumeric()) {
            // A time after the date is ignored, and -, . or / can separate the parts.
            cleaned = date.split("[\\sT]")[0].replaceAll("[-.]", "/");
        }
        try {
            return LocalDate.parse(cleaned, format.formatter());
        } catch (DateTimeParseException e) {
            throw new UnsuccessfulTransactionRetrieval("Invalid date '" + date + "', expected " + format.example());
        }
    }

    // Pound signs, commas and spaces are ignored, so "£1,234.50" reads as 1234.50. "(12.00)",
    // "12.00 DR" and "−12.00" are negative; "12.00 CR" is positive.
    private BigDecimal parseAmount(String amount) throws UnsuccessfulTransactionRetrieval {
        if (amount.isEmpty()) {
            throw new UnsuccessfulTransactionRetrieval("Missing amount");
        }
        String cleaned = amount.replaceAll("[£,\\s]", "").replace('\u2212', '-').toUpperCase(Locale.ROOT);
        boolean negative = false;
        if (cleaned.startsWith("(") && cleaned.endsWith(")")) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
            negative = true;
        } else if (cleaned.endsWith("DR")) {
            cleaned = cleaned.substring(0, cleaned.length() - 2);
            negative = true;
        } else if (cleaned.endsWith("CR")) {
            cleaned = cleaned.substring(0, cleaned.length() - 2);
        }
        try {
            BigDecimal value = new BigDecimal(cleaned);
            return negative ? value.abs().negate() : value;
        } catch (NumberFormatException e) {
            throw new UnsuccessfulTransactionRetrieval("Invalid amount '" + amount + "'");
        }
    }

    // Other layouts: the account number is checked only when the file's row and the account both
    // have one. The row matches if any part of the cell has the account number's digits, or for a
    // masked number such as XXXX1234, its last four or more digits.
    private void verifyAccountNumber(String accountCell, BankAccount bankAccount, int rowNumber) {
        String accountNumber = digits(bankAccount.getAccountNumber());
        if (accountCell.isEmpty() || accountNumber.isEmpty()) {
            return;
        }
        String allDigits = bankAccount.getAccountNumber().replaceAll("\\D", "");
        for (String part : accountCell.split("\\s+")) {
            boolean masked = part.matches(".*[Xx*•].*");
            String shownDigits = part.replaceAll("\\D", "");
            if (digits(part).equals(accountNumber)
                    || (masked && shownDigits.length() >= 4 && allDigits.endsWith(shownDigits))) {
                return;
            }
        }
        throw new IllegalArgumentException("Row " + rowNumber + " is for a different account than the one selected.");
    }

    private void verifyBarclaysAccount(String accountCell, BankAccount bankAccount, int rowNumber) throws UnsuccessfulTransactionRetrieval {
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
        if (column == null) {
            return "";
        }
        String headerName = columns.get(column.trim().toLowerCase(Locale.ROOT));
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

    // Digits only, without leading zeros.
    private String digits(String value) {
        return value == null ? "" : value.replaceAll("\\D", "").replaceFirst("^0+(?=\\d)", "");
    }

    private String normalise(String value) {
        return value == null ? "" : value.replaceAll("[\\s-]", "");
    }
}
