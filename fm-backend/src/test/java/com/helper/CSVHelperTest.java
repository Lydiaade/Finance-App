package com.helper;

import com.dto.BankAccount;
import com.dto.ColumnMatch;
import com.dto.DateFormatOption;
import com.dto.PayeeSegmentRule;
import com.dto.PayeeTypeRule;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.response.SkippedRowResponse;
import com.exceptions.InvalidCsvFileException;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.PayeeTypeRuleRepository;
import com.repository.SegmentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class CSVHelperTest {

    private static final String HEADER = "Number,Date,Account,Amount,Subcategory,Memo\n";

    @InjectMocks
    private CSVHelper csvHelper;

    @Mock
    private PayeeSegmentRuleRepository payeeSegmentRuleRepository;

    @Mock
    private PayeeTypeRuleRepository payeeTypeRuleRepository;

    @Mock
    private SegmentRepository segmentRepository;

    private BankAccount testAccount() {
        return new BankAccount("Current Account", "SORTNUMBER", "ACCNUMBER", new BigDecimal(2000), LocalDate.now());
    }

    private CsvParseResult parse(String content) throws IOException, InvalidCsvFileException {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        return csvHelper.parseTransactions(content, testAccount());
    }

    private Transaction onlyTransaction(CsvParseResult result) {
        assertEquals(1, result.rows().size());
        return result.rows().get(0).transaction();
    }

    // FM-19 AC-9 - a transaction whose paid_to matches an existing rule gets the rule's segment
    // on import, not the entity's "Undefined" default.
    @Test
    public void importedTransactionUsesMatchingPayeeRuleSegment() throws Exception {
        when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        when(payeeSegmentRuleRepository.findByPaidTo("BAR BRUNO"))
                .thenReturn(Optional.of(new PayeeSegmentRule("BAR BRUNO", "Eating Out")));

        CsvParseResult result = csvHelper.parseTransactions(Files.readString(Path.of("src/test/resources/testData.csv")), testAccount());

        Transaction matched = result.rows().stream()
                .map(CsvParseResult.ParsedRow::transaction)
                .filter(t -> "BAR BRUNO".equals(t.getPaid_to()))
                .findFirst()
                .orElseThrow();
        assertEquals("Eating Out", matched.getSegment());
    }

    // FM-19 AC-9 regression - a transaction with no matching rule still defaults to "Undefined".
    @Test
    public void importedTransactionWithNoMatchingRuleStillDefaultsToUndefined() throws Exception {
        CsvParseResult result = parse(Files.readString(Path.of("src/test/resources/testData.csv")));

        Transaction unmatched = result.rows().stream()
                .map(CsvParseResult.ParsedRow::transaction)
                .filter(t -> "BAR BRUNO".equals(t.getPaid_to()))
                .findFirst()
                .orElseThrow();
        assertEquals("Undefined", unmatched.getSegment());
    }

    @Test
    public void importedTransactionUsesThePayeesRememberedType() throws Exception {
        when(payeeTypeRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        when(payeeTypeRuleRepository.findByPaidTo("BARCLAYCARD"))
                .thenReturn(Optional.of(new PayeeTypeRule("BARCLAYCARD", TransactionType.TRANSFER)));

        CsvParseResult result = parse(HEADER
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,-250,Bill Payment,BARCLAYCARD\n"
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,-5,Card Purchase,SHOP\n");

        assertEquals(TransactionType.TRANSFER, result.rows().get(0).transaction().getType());
        assertEquals(TransactionType.SPENDING, result.rows().get(1).transaction().getType());
    }

    @Test
    public void importedRefundWithNoRuleDefaultsToSpending() throws Exception {
        CsvParseResult result = parse(HEADER + "0,01/04/2022,SORTNUMBER ACCNUMBER,15.00,Card Purchase,SHOP\n");

        assertEquals(TransactionType.SPENDING, onlyTransaction(result).getType());
    }

    @Test
    public void parsesTheSampleFileAndIgnoresItsBlankTrailingRow() throws Exception {
        CsvParseResult result = parse(Files.readString(Path.of("src/test/resources/testData.csv")));

        assertEquals(2, result.rows().size());
        assertTrue(result.skippedRows().isEmpty());
        Transaction first = result.rows().get(0).transaction();
        assertEquals(LocalDate.of(2022, 3, 31), first.getDate());
        assertEquals(new BigDecimal("-9"), first.getAmount());
        assertEquals("Debit", first.getCategory());
        assertEquals("BAR BRUNO", first.getPaid_to());
        assertEquals("ON 29 MAR CPM", first.getMemo());
    }

    @Test
    public void keepsCommasInsideAQuotedPayeeAndMemo() throws Exception {
        CsvParseResult result = parse(HEADER
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,-12.50,Debit,\"SMITH, JONES & CO\tREF 1, 2\"\n");

        Transaction transaction = onlyTransaction(result);
        assertEquals("SMITH, JONES & CO", transaction.getPaid_to());
        assertEquals("REF 1, 2", transaction.getMemo());
        assertEquals(new BigDecimal("-12.50"), transaction.getAmount());
    }

    @Test
    public void acceptsARowWithNoMemo() throws Exception {
        CsvParseResult result = parse(HEADER + "0,01/04/2022,SORTNUMBER ACCNUMBER,-3,Debit,TESCO STORES\n");

        Transaction transaction = onlyTransaction(result);
        assertEquals("TESCO STORES", transaction.getPaid_to());
        assertEquals("", transaction.getMemo());
    }

    @Test
    public void findsColumnsByHeaderNameWhateverTheOrder() throws Exception {
        CsvParseResult result = parse("memo,AMOUNT,Account,Date\n"
                + "\"TESCO\tWEEKLY\",-20.00,SORTNUMBER ACCNUMBER,02/04/2022\n");

        Transaction transaction = onlyTransaction(result);
        assertEquals(LocalDate.of(2022, 4, 2), transaction.getDate());
        assertEquals(new BigDecimal("-20.00"), transaction.getAmount());
        assertEquals("TESCO", transaction.getPaid_to());
        assertEquals("", transaction.getCategory());
    }

    @Test
    public void skipsBadRowsWithTheirRowNumberAndReasonAndKeepsTheRest() throws Exception {
        CsvParseResult result = parse(HEADER
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,-1,Debit,GOOD ONE\n"
                + "0,31/02/2022,SORTNUMBER ACCNUMBER,-1,Debit,BAD DATE\n"
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,abc,Debit,BAD AMOUNT\n"
                + "0,,SORTNUMBER ACCNUMBER,-1,Debit,NO DATE\n"
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,,Debit,NO AMOUNT\n"
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,-1,Debit,\"\t\"\n"
                + "0,01/04/2022,SORTNUMBER,-1,Debit,NO ACCOUNT NUMBER\n"
                + "0,01/04/2022\n"
                + "0,02/04/2022,SORTNUMBER ACCNUMBER,5,Credit,GOOD TWO\n");

        assertEquals(2, result.rows().size());
        assertEquals(2, result.rows().get(0).rowNumber());
        assertEquals(10, result.rows().get(1).rowNumber());
        assertEquals(List.of(
                new SkippedRowResponse(3, "Invalid date '31/02/2022', expected dd/mm/yyyy"),
                new SkippedRowResponse(4, "Invalid amount 'abc'"),
                new SkippedRowResponse(5, "Missing date"),
                new SkippedRowResponse(6, "Missing amount"),
                new SkippedRowResponse(7, "Missing payee"),
                new SkippedRowResponse(8, "Account should be a sort code and account number"),
                new SkippedRowResponse(9, "Account should be a sort code and account number")
        ), result.skippedRows());
    }

    @Test
    public void rejectsTheFileWhenOnlyTheSortCodeMatches() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> parse(HEADER
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,-1,Debit,FINE\n"
                + "0,01/04/2022,SORTNUMBER 99999999,-1,Debit,OTHER ACCOUNT\n"));

        assertEquals("Row 3 is for a different account than the one selected.", exception.getMessage());
    }

    @Test
    public void rejectsTheFileWhenOnlyTheAccountNumberMatches() {
        assertThrows(IllegalArgumentException.class, () -> parse(HEADER
                + "0,01/04/2022,OTHERSORT ACCNUMBER,-1,Debit,OTHER ACCOUNT\n"));
    }

    @Test
    public void matchesSortCodesWrittenWithOrWithoutDashes() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Current Account", "112233", "12345678", BigDecimal.ZERO, LocalDate.now());

        CsvParseResult result = csvHelper.parseTransactions(HEADER
                + "0,01/04/2022,11-22-33 12345678,-1,Debit,SHOP\n", account);

        assertEquals(1, result.rows().size());
    }

    @Test
    public void anAccountWithoutASortCodeOrAccountNumberIsOnlyCheckedOnWhatItHas() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount card = new BankAccount("Credit card", null, null, BigDecimal.ZERO, LocalDate.now());
        BankAccount noSortCode = new BankAccount("Savings", null, "12345678", BigDecimal.ZERO, LocalDate.now());

        assertEquals(1, csvHelper.parseTransactions(HEADER + "0,01/04/2022,ANY 99999999,-1,Debit,SHOP\n", card).rows().size());
        assertEquals(1, csvHelper.parseTransactions(HEADER + "0,01/04/2022,ANY 12345678,-1,Debit,SHOP\n", noSortCode).rows().size());
        assertThrows(IllegalArgumentException.class,
                () -> csvHelper.parseTransactions(HEADER + "0,01/04/2022,ANY 99999999,-1,Debit,SHOP\n", noSortCode));
    }

    @Test
    public void aSortCodeSavedAsJustDashesCountsAsNoSortCode() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Old", "--", "12345678", BigDecimal.ZERO, LocalDate.now());

        assertEquals(1, csvHelper.parseTransactions(HEADER + "0,01/04/2022,11-22-33 12345678,-1,Debit,SHOP\n", account).rows().size());
    }

    @Test
    public void rejectsAFileMissingRequiredColumns() {
        InvalidCsvFileException exception = assertThrows(InvalidCsvFileException.class,
                () -> parse("Number,Date,Memo\n0,01/04/2022,SHOP\n"));

        assertEquals("The file is missing these columns: Account, Amount.", exception.getMessage());
    }

    @Test
    public void rejectsAFileWithNoTransactions() {
        InvalidCsvFileException exception = assertThrows(InvalidCsvFileException.class, () -> parse(HEADER + ",,,,,\n"));

        assertEquals("The file has no transactions.", exception.getMessage());
    }

    @Test
    public void rejectsAnEmptyFile() {
        assertThrows(InvalidCsvFileException.class, () -> parse(""));
    }

    @Test
    public void rejectsAFileWithAnUnclosedQuote() {
        assertThrows(InvalidCsvFileException.class, () -> parse(HEADER
                + "0,01/04/2022,SORTNUMBER ACCNUMBER,-1,Debit,\"NEVER CLOSED\n"));
    }

    @Test
    public void ignoresAByteOrderMarkAtTheStartOfTheFile() throws Exception {
        CsvParseResult result = parse("﻿Date,Account,Amount,Memo\n01/04/2022,SORTNUMBER ACCNUMBER,-1,SHOP\n");

        assertEquals(1, result.rows().size());
    }

    private ColumnMatch simpleMatch(DateFormatOption format) {
        ColumnMatch match = new ColumnMatch();
        match.setDateColumn("When");
        match.setPayeeColumn("Who");
        match.setAmountColumn("How much");
        match.setNoteColumn("Ref");
        match.setDateFormat(format);
        return match;
    }

    @Test
    public void eachDateFormatIsReadWithAnySeparatorAndATimeIgnored() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Card", null, null, BigDecimal.ZERO, LocalDate.now());

        assertEquals(LocalDate.of(2026, 12, 18), csvHelper.parseTransactions("When,Who,How much\n12/18/2026,SHOP,-1\n",
                account, simpleMatch(DateFormatOption.MONTH_DAY_YEAR)).rows().get(0).transaction().getDate());
        assertEquals(LocalDate.of(2026, 12, 18), csvHelper.parseTransactions("When,Who,How much\n2026-12-18 10:42:00,SHOP,-1\n",
                account, simpleMatch(DateFormatOption.YEAR_MONTH_DAY)).rows().get(0).transaction().getDate());
        assertEquals(LocalDate.of(2026, 12, 18), csvHelper.parseTransactions("When,Who,How much\n18.12.2026,SHOP,-1\n",
                account, simpleMatch(DateFormatOption.DAY_MONTH_YEAR)).rows().get(0).transaction().getDate());
        assertEquals(LocalDate.of(2026, 12, 18), csvHelper.parseTransactions("When,Who,How much\n18 Dec 2026,SHOP,-1\n",
                account, simpleMatch(DateFormatOption.DAY_MONTH_NAME_YEAR)).rows().get(0).transaction().getDate());
        assertEquals(new SkippedRowResponse(2, "Invalid date '18/12/2026', expected mm/dd/yyyy"), csvHelper.parseTransactions(
                "When,Who,How much\n18/12/2026,SHOP,-1\n", account, simpleMatch(DateFormatOption.MONTH_DAY_YEAR)).skippedRows().get(0));
    }

    @Test
    public void amountsCanHavePoundSignsAndCommasAndTheNoteBecomesTheMemo() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Card", null, null, BigDecimal.ZERO, LocalDate.now());

        Transaction transaction = csvHelper.parseTransactions("When,Who,How much,Ref\n18/12/2026,SHOP,\"-£1,234.50\",ORDER 12\n",
                account, simpleMatch(DateFormatOption.DAY_MONTH_YEAR)).rows().get(0).transaction();

        assertEquals(new BigDecimal("-1234.50"), transaction.getAmount());
        assertEquals("SHOP", transaction.getPaid_to());
        assertEquals("ORDER 12", transaction.getMemo());
    }

    @Test
    public void otherLayoutsCheckOnlyTheAccountNumberAndOnlyWhenBothHaveOne() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Halifax", "99-99-99", "12345678", BigDecimal.ZERO, LocalDate.now());
        ColumnMatch match = simpleMatch(DateFormatOption.DAY_MONTH_YEAR);
        match.setAccountColumn("Acc");

        assertEquals(3, csvHelper.parseTransactions("When,Who,How much,Acc\n"
                + "18/12/2026,A,-1,11-22-33 12345678\n"
                + "18/12/2026,B,-1,12345678\n"
                + "18/12/2026,C,-1,\n", account, match).rows().size());
        assertThrows(IllegalArgumentException.class, () -> csvHelper.parseTransactions("When,Who,How much,Acc\n"
                + "18/12/2026,A,-1,87654321\n", account, match));
    }

    @Test
    public void theLayoutIsTheColumnNamesAndTheFirstRowOfValues() throws Exception {
        FileLayout layout = csvHelper.readLayout("\uFEFFDate, Description ,Amount\n\n18/12/2026,PRET,6.45\n19/12/2026,BOOTS,1\n");

        assertEquals(List.of("Date", "Description", "Amount"), layout.columns());
        assertEquals("PRET", layout.examples().get("Description"));
    }

    @Test
    public void monthNamesAreReadInAnyCaseIncludingSeptember() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Card", null, null, BigDecimal.ZERO, LocalDate.now());

        CsvParseResult result = csvHelper.parseTransactions("When,Who,How much\n05 Sep 2024,A,-1\n05 SEP 2024,B,-1\n05 jan 2024,C,-1\n",
                account, simpleMatch(DateFormatOption.DAY_MONTH_NAME_YEAR));

        assertEquals(List.of(LocalDate.of(2024, 9, 5), LocalDate.of(2024, 9, 5), LocalDate.of(2024, 1, 5)),
                result.rows().stream().map(row -> row.transaction().getDate()).toList());
    }

    // The match says dd/mm/yyyy, as one saved before these dates were recognised would.
    @Test
    public void fullMonthNamesAndTimesWithAZoneAreReadWhateverFormatIsChosen() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Card", null, null, BigDecimal.ZERO, LocalDate.now());

        CsvParseResult result = csvHelper.parseTransactions("When,Who,How much\n"
                        + "27 February 2026,A,-1\n2026-07-28 20:39:32+00:00,B,-1\n2026-07-31 23:30:00+00:00,C,-1\n05/06/2026,D,-1\n",
                account, simpleMatch(DateFormatOption.DAY_MONTH_YEAR));

        assertEquals(List.of(), result.skippedRows());
        assertEquals(List.of(LocalDate.of(2026, 2, 27), LocalDate.of(2026, 7, 28), LocalDate.of(2026, 8, 1), LocalDate.of(2026, 6, 5)),
                result.rows().stream().map(row -> row.transaction().getDate()).toList());
    }

    @Test
    public void bracketsDrCrAndTheMinusSignAreReadAsSigns() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Card", null, null, BigDecimal.ZERO, LocalDate.now());

        CsvParseResult result = csvHelper.parseTransactions("When,Who,How much\n"
                + "2024-01-05T10:00,A,(12.00)\n2024-01-05,B,12.00 DR\n2024-01-05,C,12.00 CR\n2024-01-05,D,\u221212.00\n",
                account, simpleMatch(DateFormatOption.YEAR_MONTH_DAY));

        assertEquals(List.of("-12.00", "-12.00", "12.00", "-12.00"),
                result.rows().stream().map(row -> row.transaction().getAmount().toPlainString()).toList());
    }

    @Test
    public void maskedNumbersApostrophesAndLeadingZerosStillMatchTheAccount() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Card", null, "01234567", BigDecimal.ZERO, LocalDate.now());
        ColumnMatch match = simpleMatch(DateFormatOption.DAY_MONTH_YEAR);
        match.setAccountColumn("Acc");

        assertEquals(3, csvHelper.parseTransactions("When,Who,How much,Acc\n"
                + "18/12/2026,A,-1,XXXX-4567\n18/12/2026,B,-1,'01234567\n18/12/2026,C,-1,1234567\n", account, match).rows().size());
        assertThrows(IllegalArgumentException.class, () -> csvHelper.parseTransactions("When,Who,How much,Acc\n"
                + "18/12/2026,A,-1,XXXX-9999\n", account, match));
    }

    @Test
    public void aFileWithoutTheAccountColumnIsntChecked() throws Exception {
        lenient().when(payeeSegmentRuleRepository.findByPaidTo(anyString())).thenReturn(Optional.empty());
        BankAccount account = new BankAccount("Card", null, "12345678", BigDecimal.ZERO, LocalDate.now());
        ColumnMatch match = simpleMatch(DateFormatOption.DAY_MONTH_YEAR);
        match.setAccountColumn("Acc");

        assertEquals(1, csvHelper.parseTransactions("When,Who,How much\n18/12/2026,A,-1\n", account, match).rows().size());
    }
}
