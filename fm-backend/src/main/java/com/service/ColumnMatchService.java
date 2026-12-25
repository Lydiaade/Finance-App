package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.ColumnMatch;
import com.dto.DateFormatOption;
import com.dto.ImportPreset;
import com.dto.request.ColumnMatchRequest;
import com.dto.response.FileLayoutResponse;
import com.helper.CSVHelper;
import com.helper.FileLayout;
import com.repository.ColumnMatchRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// Each account's column match: which column of its bank files holds what.
@Service
public class ColumnMatchService {

    private static final List<String> BARCLAYS_COLUMNS = List.of("date", "account", "amount", "memo");
    private static final List<String> DATE_NAMES = List.of("date", "transaction date", "posted date", "posting date", "completed date");
    private static final List<String> PAYEE_NAMES = List.of("description", "transaction description", "payee", "merchant", "name", "details", "memo");
    private static final List<String> AMOUNT_NAMES = List.of("amount", "value", "amount (gbp)", "billing amount");
    private static final List<String> MONEY_IN_NAMES = List.of("credit amount", "paid in", "money in", "credit", "in");
    private static final List<String> MONEY_OUT_NAMES = List.of("debit amount", "paid out", "money out", "debit", "out");
    private static final List<String> NOTE_NAMES = List.of("reference", "notes", "note", "additional information");
    private static final List<String> ACCOUNT_NAMES = List.of("account number", "account");
    private static final List<String> CATEGORY_NAMES = List.of("subcategory", "transaction type", "type");

    @Autowired
    private ColumnMatchRepository columnMatchRepository;

    public Optional<ColumnMatch> getMatch(int accountId) {
        return columnMatchRepository.findByAccount_Id(accountId);
    }

    // The match to import this file with: the account's saved one if the file has its columns.
    // An account with no match that gets a Barclays file is offered the Barclays layout, which
    // the caller saves once the file has imported.
    public Optional<ColumnMatch> matchFor(BankAccount account, FileLayout layout) {
        Optional<ColumnMatch> saved = getMatch(account.getId());
        if (saved.isPresent()) {
            return fits(saved.get(), layout) ? saved : Optional.empty();
        }
        if (looksLikeBarclays(layout)) {
            return Optional.of(ColumnMatch.barclays(account));
        }
        return Optional.empty();
    }

    public void saveIfNew(ColumnMatch match) {
        if (match.getId() == 0) {
            columnMatchRepository.save(match);
        }
    }

    public FileLayoutResponse describe(BankAccount account, FileLayout layout) {
        Optional<ColumnMatch> saved = getMatch(account.getId());
        boolean savedFits = saved.isPresent() && fits(saved.get(), layout);
        ColumnMatch suggestion = savedFits ? saved.get() : guess(account, layout);
        return new FileLayoutResponse(layout.columns(), layout.examples(), suggestion, savedFits);
    }

    // Sending the Barclays preset back unchanged keeps the Barclays layout and its rules.
    @Transactional
    public ColumnMatch saveMatch(BankAccount account, ColumnMatchRequest request) {
        if (request.preset() == ImportPreset.BARCLAYS) {
            ColumnMatch barclays = ColumnMatch.barclays(account);
            getMatch(account.getId()).ifPresent(existing -> columnMatchRepository.delete(existing));
            columnMatchRepository.flush();
            return columnMatchRepository.save(barclays);
        }
        String date = required(request.dateColumn(), "Choose the date column");
        String payee = required(request.payeeColumn(), "Choose the column with who was paid");
        String amount = optional(request.amountColumn());
        String moneyIn = optional(request.moneyInColumn());
        String moneyOut = optional(request.moneyOutColumn());
        if (amount == null && moneyIn == null && moneyOut == null) {
            throw new IllegalArgumentException("Choose an amount column, or money in and money out columns");
        }
        if (amount != null && (moneyIn != null || moneyOut != null)) {
            throw new IllegalArgumentException("Use either one amount column or money in and money out columns, not both");
        }
        if (request.dateFormat() == null) {
            throw new IllegalArgumentException("Choose how dates are written");
        }
        List<String> chosen = new ArrayList<>();
        for (String column : new String[]{date, payee, amount, moneyIn, moneyOut, optional(request.noteColumn()),
                optional(request.accountColumn()), optional(request.categoryColumn())}) {
            if (column != null) {
                if (chosen.contains(column.toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("'" + column + "' is chosen for two things");
                }
                chosen.add(column.toLowerCase(Locale.ROOT));
            }
        }

        ColumnMatch match = getMatch(account.getId()).orElseGet(ColumnMatch::new);
        match.setAccount(account);
        match.setDateColumn(date);
        match.setPayeeColumn(payee);
        match.setAmountColumn(amount);
        match.setMoneyInColumn(moneyIn);
        match.setMoneyOutColumn(moneyOut);
        match.setNoteColumn(optional(request.noteColumn()));
        match.setAccountColumn(optional(request.accountColumn()));
        match.setCategoryColumn(optional(request.categoryColumn()));
        match.setDateFormat(request.dateFormat());
        match.setPurchasesPositive(amount != null && Boolean.TRUE.equals(request.purchasesPositive()));
        match.setPreset(null);
        return columnMatchRepository.save(match);
    }

    // Barclays's columns, with the sort code and account number together in the Account column.
    private boolean looksLikeBarclays(FileLayout layout) {
        if (!hasAll(layout, BARCLAYS_COLUMNS)) {
            return false;
        }
        String accountCell = layout.examples().entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase("account"))
                .map(entry -> entry.getValue().trim())
                .findFirst().orElse("");
        return accountCell.split("\\s+").length == 2;
    }

    private boolean fits(ColumnMatch match, FileLayout layout) {
        return hasAll(layout, CSVHelper.requiredColumns(match).stream()
                .map(column -> column.trim().toLowerCase(Locale.ROOT)).toList());
    }

    private boolean hasAll(FileLayout layout, List<String> lowerCaseColumns) {
        Set<String> present = layout.columns().stream()
                .map(column -> column.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        return present.containsAll(lowerCaseColumns);
    }

    // A first guess from the column names and the first row, for the matching screen to start from.
    private ColumnMatch guess(BankAccount account, FileLayout layout) {
        if (looksLikeBarclays(layout)) {
            return ColumnMatch.barclays(account);
        }
        List<String> unused = new ArrayList<>(layout.columns());
        ColumnMatch match = new ColumnMatch();
        match.setAccount(account);
        match.setDateColumn(take(unused, DATE_NAMES));
        match.setMoneyInColumn(take(unused, MONEY_IN_NAMES));
        match.setMoneyOutColumn(take(unused, MONEY_OUT_NAMES));
        if (match.getMoneyInColumn() == null || match.getMoneyOutColumn() == null) {
            match.setMoneyInColumn(null);
            match.setMoneyOutColumn(null);
            match.setAmountColumn(take(unused, AMOUNT_NAMES));
        }
        match.setPayeeColumn(take(unused, PAYEE_NAMES));
        match.setNoteColumn(take(unused, NOTE_NAMES));
        match.setAccountColumn(take(unused, ACCOUNT_NAMES));
        match.setCategoryColumn(take(unused, CATEGORY_NAMES));
        match.setDateFormat(guessDateFormat(match.getDateColumn() == null ? "" : layout.examples().getOrDefault(match.getDateColumn(), "")));
        match.setPurchasesPositive(account.getAccountType() == BankAccountType.CREDIT_CARD && match.getAmountColumn() != null);
        return match;
    }

    private String take(List<String> unused, List<String> names) {
        for (String name : names) {
            for (String column : unused) {
                if (column.trim().equalsIgnoreCase(name)) {
                    unused.remove(column);
                    return column;
                }
            }
        }
        return null;
    }

    private DateFormatOption guessDateFormat(String example) {
        String date = example.trim().split("\\s+")[0];
        if (date.matches("\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}")) {
            return DateFormatOption.YEAR_MONTH_DAY;
        }
        if (example.trim().matches("\\d{1,2} [A-Za-z]{3} \\d{4}.*")) {
            return DateFormatOption.DAY_MONTH_NAME_YEAR;
        }
        String[] parts = date.split("[-/.]");
        if (parts.length == 3 && parts[1].matches("\\d+") && Integer.parseInt(parts[1]) > 12) {
            return DateFormatOption.MONTH_DAY_YEAR;
        }
        return DateFormatOption.DAY_MONTH_YEAR;
    }

    private String required(String column, String message) {
        String value = optional(column);
        if (value == null) {
            throw new IllegalArgumentException(message);
        }
        return value;
    }

    private String optional(String column) {
        return column == null || column.isBlank() ? null : column.trim();
    }
}
