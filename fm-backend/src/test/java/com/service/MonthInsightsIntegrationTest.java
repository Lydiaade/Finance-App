package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.FileUpload;
import com.dto.Segment;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.dto.response.MonthDifferencesResponse;
import com.dto.response.MonthlyDashboardResponse;
import com.dto.response.PayeeSpendingResponse;
import com.dto.response.SegmentBudgetLineResponse;
import com.dto.response.SegmentDifferenceResponse;
import com.repository.AccountRepository;
import com.repository.FileUploadRepository;
import com.repository.SegmentRepository;
import com.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({MonthInsightsService.class, DashboardService.class, SegmentService.class, BudgetService.class, SettingsService.class})
class MonthInsightsIntegrationTest {

    private static final YearMonth MARCH = YearMonth.of(2026, 3);

    @Autowired private MonthInsightsService monthInsightsService;
    @Autowired private DashboardService dashboardService;
    @Autowired private SegmentService segmentService;
    @Autowired private BudgetService budgetService;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private SegmentRepository segmentRepository;
    @Autowired private FileUploadRepository fileUploadRepository;

    private BankAccount account;

    @BeforeEach
    void setUp() {
        segmentService.ensureStartingSegments();
        BankAccount current = new BankAccount("Current", null, null, BigDecimal.ZERO, LocalDate.of(2025, 1, 1));
        current.setAccountType(BankAccountType.CURRENT);
        account = accountRepository.save(current);
    }

    private void spend(String date, String amount, String segment, String payee) {
        Transaction transaction = new Transaction(LocalDate.parse(date), account, new BigDecimal(amount), "Debit", payee, "");
        transaction.setSegment(segment);
        transactionRepository.save(transaction);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private SegmentDifferenceResponse line(MonthDifferencesResponse differences, String segment) {
        return differences.segments().stream().filter(line -> line.segmentName().equals(segment)).findFirst()
                .orElseThrow(() -> new AssertionError("No line for " + segment));
    }

    @Test
    void aFinishedMonthIsComparedWholeWithTheAverageOfTheThreeBefore() {
        spend("2025-12-10", "-90.00", "Supermarket", "TESCO");
        spend("2026-01-10", "-120.00", "Supermarket", "TESCO");
        spend("2026-02-10", "-150.00", "Supermarket", "TESCO");
        spend("2026-03-31", "-200.00", "Supermarket", "TESCO");
        spend("2026-02-14", "-255.00", "Holidays", "AIRLINE");

        MonthDifferencesResponse differences = monthInsightsService.getDifferences(MARCH);

        assertTrue(differences.wholeMonth());
        assertEquals(31, differences.throughDay());
        SegmentDifferenceResponse food = line(differences, "Supermarket");
        assertMoney("200.00", food.actual());
        assertMoney("120.00", food.usual());
        assertMoney("80.00", food.difference());
        assertMoney("-85.00", line(differences, "Holidays").difference());
        assertEquals("Holidays", differences.segments().get(0).segmentName());
    }

    @Test
    void refundsTypedAsSpendingReduceItAndUncategorisedSpendingIsCounted() {
        spend("2026-03-05", "-50.00", "Shopping", "SHOP");
        Transaction refund = new Transaction(LocalDate.of(2026, 3, 6), account, new BigDecimal("20.00"), "Debit", "SHOP REFUND", "");
        refund.setSegment("Shopping");
        refund.setType(TransactionType.SPENDING);
        transactionRepository.save(refund);
        spend("2026-03-07", "-9.99", "Undefined", "MYSTERY");

        MonthDifferencesResponse differences = monthInsightsService.getDifferences(MARCH);

        assertMoney("30.00", line(differences, "Shopping").actual());
        assertMoney("9.99", line(differences, "Uncategorised").actual());
    }

    @Test
    void thisMonthIsCountedToToday() {
        LocalDate today = LocalDate.now(ZoneId.of("Europe/London"));

        MonthDifferencesResponse differences = monthInsightsService.getDifferences(YearMonth.from(today));

        assertFalse(differences.wholeMonth());
        assertEquals(today.getDayOfMonth(), differences.throughDay());
        assertTrue(monthInsightsService.getDifferences(YearMonth.from(today).plusMonths(1)).segments().isEmpty());
    }

    @Test
    void aSegmentsPayeesAreListedLargestFirst() {
        spend("2026-03-01", "-34.50", "Shopping", "H&M");
        spend("2026-03-02", "-40.00", "Shopping", "AMAZON");
        spend("2026-03-03", "-22.00", "Shopping", "AMAZON");
        spend("2026-03-04", "-5.00", "Supermarket", "TESCO");

        List<PayeeSpendingResponse> payees = monthInsightsService.getPayees(MARCH, "shopping");

        assertEquals(List.of("AMAZON", "H&M"), payees.stream().map(PayeeSpendingResponse::payee).toList());
        assertMoney("62.00", payees.get(0).amount());
        assertThrows(IllegalArgumentException.class, () -> monthInsightsService.getPayees(MARCH, " "));
    }

    @Test
    void aSegmentCanBeSetAsideAndItsLineSaysSo() throws FileNotFoundException {
        Segment holidays = segmentRepository.findByNameIgnoreCase("Holidays").orElseThrow();
        segmentService.setSetAside(holidays.getId(), true);
        spend("2026-03-10", "-100.00", "Holidays", "AIRLINE");

        MonthlyDashboardResponse month = dashboardService.getMonth(MARCH);

        SegmentBudgetLineResponse line = month.groups().stream().flatMap(group -> group.segments().stream())
                .filter(l -> l.segmentName().equals("Holidays")).findFirst().orElseThrow();
        assertTrue(line.setAside());
    }

    @Test
    void mergingASetAsideSegmentKeepsTheTargetSetAside() throws FileNotFoundException {
        Segment holidays = segmentRepository.findByNameIgnoreCase("Holidays").orElseThrow();
        Segment leisure = segmentRepository.findByNameIgnoreCase("Leisure").orElseThrow();
        segmentService.setSetAside(holidays.getId(), true);

        segmentService.mergeSegment(holidays.getId(), leisure.getId());

        assertTrue(segmentRepository.findById(leisure.getId()).orElseThrow().isSetAside());
    }

    @Test
    void theMonthSaysWhenFilesWereLastImported() {
        fileUploadRepository.save(new FileUpload(null, "a.csv", 0, 0, LocalDateTime.of(2026, 3, 18, 9, 0), new ArrayList<>(), account));
        fileUploadRepository.save(new FileUpload(null, "b.csv", 0, 0, LocalDateTime.of(2026, 3, 20, 9, 0), new ArrayList<>(), account));

        assertEquals(LocalDate.of(2026, 3, 20), dashboardService.getMonth(MARCH).latestImportDate());
    }
}
