package com.service;

import com.dto.AccountBalance;
import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.IsaKind;
import com.dto.SegmentRole;
import com.dto.TransactionType;
import com.dto.FileUpload;
import com.dto.MonthlyTransactionTotal;
import com.dto.Transaction;
import com.dto.request.NewBankAccountRequest;
import com.dto.request.RecordBalanceRequest;
import com.dto.request.UpdateAccountRequest;
import com.dto.response.AccountBalanceResponse;
import com.dto.response.AccountMonthResponse;
import com.dto.response.AccountSummaryResponse;
import com.dto.response.NetWorthResponse;
import com.repository.AccountRepository;
import com.repository.AccountBalanceRepository;
import com.repository.ColumnMatchRepository;
import com.repository.FileUploadRepository;
import com.repository.SegmentRepository;
import com.repository.TransactionRepository;
import com.repository.TransactionSpecifications;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class AccountService {

    private static final int MAXIMUM_NAME_LENGTH = 100;
    private static final BigDecimal MAXIMUM_BALANCE = new BigDecimal("1000000000");
    private static final String DEFAULT_CURRENCY = "GBP";
    private static final List<String> BANK_SUGGESTIONS = List.of(
            "American Express", "Barclays", "Barclaycard", "Chase", "Coventry Building Society", "First Direct",
            "Halifax", "HSBC", "Lloyds", "Marcus", "Monzo", "Nationwide", "NatWest", "Nutmeg", "Santander",
            "Starling", "Trading 212", "Vanguard");

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private FileUploadRepository fileUploadRepository;

    @Autowired
    private FinanceManagerService financeManagerService;

    @Autowired
    private SegmentRepository segmentRepository;

    @Autowired
    private ColumnMatchRepository columnMatchRepository;

    @Autowired
    private TransferService transferService;

    @Autowired
    private AccountBalanceRepository accountBalanceRepository;

    public List<BankAccount> getAllAccounts() {
        return accountRepository.findAll();
    }

    public BankAccount getAccount(int id) throws FileNotFoundException {
        Optional<BankAccount> account = accountRepository.findById(id);
        if (account.isEmpty()) {
            throw new FileNotFoundException("This account does not exist");
        }
        return account.get();
    }

    public BankAccount updateAccountBalance(int id, BigDecimal currentBalance, LocalDate currentBalanceDate) throws FileNotFoundException {
        if (currentBalance == null || currentBalanceDate == null) {
            throw new IllegalArgumentException("Both currentBalance and currentBalanceDate are required");
        }
        BankAccount account = getAccount(id);
        // A recorded balance on or after this date would still win, so the change would do nothing.
        List<AccountBalance> recorded = accountBalanceRepository.findAllByAccount_IdOrderByBalanceDateDescIdDesc(id);
        if (!recorded.isEmpty() && !recorded.get(0).getBalanceDate().isBefore(currentBalanceDate)) {
            throw new IllegalArgumentException("A balance has been recorded on or after this date. Use Update balance instead.");
        }
        account.setCurrentBalance(currentBalance);
        account.setCurrentBalanceDate(currentBalanceDate);
        return accountRepository.save(account);
    }

    // The balance it's worked out from (opening or recorded) and the worked-out balance.
    public AccountBalanceResponse getAccountBalance(int id) throws FileNotFoundException {
        BankAccount account = getAccount(id);
        BalanceAnchor anchor = financeManagerService.anchorFor(account);
        return new AccountBalanceResponse(anchor.amount(), anchor.date(),
                financeManagerService.calculateAccountBalance(account, anchor));
    }

    public List<Transaction> getAccountTransactions(int id) {
        return transactionRepository.findAllByAccount_Id(id);
    }

    public List<MonthlyTransactionTotal> getAccountAnnualMonthlyTransactions(int id) {
        LocalDate yearPriorToToday = LocalDate.now().minusYears(1);
        List<MonthlyTransactionTotal> annualMonthlyTransactions = new ArrayList<>();
        while (yearPriorToToday.equals(LocalDate.now()) || yearPriorToToday.isBefore(LocalDate.now())) {
            String currentMonthYear = yearPriorToToday.getMonth().getDisplayName(TextStyle.SHORT, Locale.US) + " " + yearPriorToToday.getYear();
            List<Transaction> transactions = transactionRepository.findAllByAccount_IdAndDateInMonthYear(
                    id, yearPriorToToday.getMonthValue(), yearPriorToToday.getYear());
            BigDecimal totalFlow = financeManagerService.getIncomeMinusSpending(transactions);
            MonthlyTransactionTotal newMonth = new MonthlyTransactionTotal(currentMonthYear, totalFlow);
            annualMonthlyTransactions.add(newMonth);
            yearPriorToToday = yearPriorToToday.plusMonths(1);
        }
        return annualMonthlyTransactions;
    }

    @Transactional(readOnly = true)
    public List<AccountSummaryResponse> getAccountSummaries() {
        Map<Integer, LocalDateTime> lastImports = new HashMap<>();
        for (Object[] row : fileUploadRepository.findLastImportPerAccount()) {
            lastImports.put((Integer) row[0], (LocalDateTime) row[1]);
        }
        List<AccountSummaryResponse> summaries = new ArrayList<>();
        for (BankAccount account : accountRepository.findAll(Sort.by("id"))) {
            BalanceAnchor anchor = financeManagerService.anchorFor(account);
            summaries.add(new AccountSummaryResponse(
                    account.getId(),
                    account.getName(),
                    account.getBankName(),
                    account.getAccountType(),
                    account.getIsaKind(),
                    account.isMainBankAccount(),
                    financeManagerService.calculateAccountBalance(account, anchor),
                    anchor.amount(),
                    anchor.date(),
                    lastImports.get(account.getId())));
        }
        return summaries;
    }

    // Net worth is the Accounts screen's balances added up, so it always equals the group totals.
    @Transactional(readOnly = true)
    public NetWorthResponse getNetWorth() {
        List<AccountSummaryResponse> summaries = getAccountSummaries();
        BigDecimal total = BigDecimal.ZERO;
        for (AccountSummaryResponse summary : summaries) {
            total = total.add(summary.balance());
        }
        return new NetWorthResponse(total, summaries.size());
    }

    public List<AccountBalance> getBalanceHistory(int id) throws FileNotFoundException {
        getAccount(id);
        return accountBalanceRepository.findAllByAccount_IdOrderByBalanceDateDescIdDesc(id);
    }

    // Adds to the account's history; earlier balances are kept.
    @Transactional
    public AccountBalance recordBalance(int id, RecordBalanceRequest request) throws FileNotFoundException {
        BankAccount account = getAccount(id);
        if (request.balance() == null) {
            throw new IllegalArgumentException("Enter the balance, or 0");
        }
        if (request.balanceDate() == null) {
            throw new IllegalArgumentException("Choose the date of the balance");
        }
        if (request.balanceDate().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("The balance date can't be in the future");
        }
        if (request.balance().abs().compareTo(MAXIMUM_BALANCE) > 0) {
            throw new IllegalArgumentException("That balance is too large");
        }
        return accountBalanceRepository.save(new AccountBalance(account, request.balance().setScale(2, RoundingMode.HALF_UP), request.balanceDate()));
    }

    @Transactional
    public void deleteBalance(int id, int balanceId) throws FileNotFoundException {
        AccountBalance balance = accountBalanceRepository.findById(balanceId)
                .filter(found -> found.getAccount().getId() == id)
                .orElseThrow(() -> new FileNotFoundException("This balance does not exist"));
        accountBalanceRepository.delete(balance);
    }

    // Money moved to savings follows the monthly review's rule: a Savings-role transfer on an
    // account that doesn't already hold savings. Everything else is money in or money out.
    @Transactional(readOnly = true)
    public AccountMonthResponse getAccountMonth(int id, YearMonth month) throws FileNotFoundException {
        BankAccount account = getAccount(id);
        boolean holdsSavings = account.getAccountType() != null && account.getAccountType().holdsSavings();
        SegmentRoleLookup roles = new SegmentRoleLookup(segmentRepository.findAll());
        Specification<Transaction> inMonth = Specification.where(TransactionSpecifications.hasAccountId(id))
                .and(TransactionSpecifications.dateBetween(month.atDay(1), month.atEndOfMonth()));

        BigDecimal moneyIn = BigDecimal.ZERO;
        BigDecimal moneyOut = BigDecimal.ZERO;
        BigDecimal movedToSavings = BigDecimal.ZERO;
        for (Transaction transaction : transactionRepository.findAll(inMonth)) {
            BigDecimal amount = transaction.getAmount();
            boolean savingsMove = transaction.isMove()
                    ? !holdsSavings && MoveRules.holdsSavings(transaction.getTransferAccount().getAccountType())
                    : !holdsSavings
                            && transaction.getType() == TransactionType.TRANSFER
                            && roles.roleOf(transaction.getSegment()) == SegmentRole.SAVINGS;
            if (savingsMove) {
                movedToSavings = movedToSavings.subtract(amount);
            } else if (amount.signum() > 0) {
                moneyIn = moneyIn.add(amount);
            } else {
                moneyOut = moneyOut.subtract(amount);
            }
        }
        return new AccountMonthResponse(month, moneyIn, moneyOut, movedToSavings);
    }

    // Suggestions for the bank field. Any other name can be typed.
    public List<String> getBankSuggestions() {
        return BANK_SUGGESTIONS;
    }

    @Transactional
    public BankAccount createAccount(NewBankAccountRequest request) {
        BankAccount account = new BankAccount();
        applyDetails(account, request.name(), request.accountBank(), request.accountType(),
                request.sortCode(), request.accountNumber());
        account.setIsaKind(parseIsaKind(request.isaKind(), account.getAccountType()));
        account.setCurrency(parseCurrency(request.currency()));
        account.setCurrentBalance(request.currentBalance() == null ? BigDecimal.ZERO : request.currentBalance());
        account.setCurrentBalanceDate(parseBalanceDate(request.balanceDate()));
        account = accountRepository.save(account);
        if (Boolean.TRUE.equals(request.isMainAccount())) {
            makeMain(account);
        }
        return account;
    }

    @Transactional
    public BankAccount updateAccount(int id, UpdateAccountRequest request) throws FileNotFoundException {
        BankAccount account = getAccount(id);
        applyDetails(account,
                request.name() == null ? account.getName() : request.name(),
                request.bankName() == null ? account.getBankName() : request.bankName(),
                request.accountType() == null && account.getAccountType() != null ? account.getAccountType().name() : request.accountType(),
                request.sortCode() == null ? account.getSortCode() : request.sortCode(),
                request.accountNumber() == null ? account.getAccountNumber() : request.accountNumber());
        if (request.isaKind() != null) {
            account.setIsaKind(parseIsaKind(request.isaKind(), account.getAccountType()));
        } else if (account.isIsa() && !account.getIsaKind().canBe(account.getAccountType())) {
            throw new IllegalArgumentException(cantBe(account.getAccountType()));
        }
        account = accountRepository.save(account);
        if (Boolean.TRUE.equals(request.mainAccount())) {
            makeMain(account);
        } else if (Boolean.FALSE.equals(request.mainAccount())) {
            account.setMainBankAccount(false);
            account = accountRepository.save(account);
        }
        return account;
    }

    // Only one account can be the main one.
    private void makeMain(BankAccount main) {
        for (BankAccount other : accountRepository.findAll()) {
            if (other.getId() != main.getId() && other.isMainBankAccount()) {
                other.setMainBankAccount(false);
                accountRepository.save(other);
            }
        }
        main.setMainBankAccount(true);
        accountRepository.save(main);
    }

    private void applyDetails(BankAccount account, String name, String bankName, String accountType,
                              String sortCode, String accountNumber) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Give the account a name");
        }
        if (name.trim().length() > MAXIMUM_NAME_LENGTH || (bankName != null && bankName.trim().length() > MAXIMUM_NAME_LENGTH)) {
            throw new IllegalArgumentException("Names can be up to " + MAXIMUM_NAME_LENGTH + " characters");
        }
        account.setName(name.trim());
        account.setBankName(normaliseBankName(bankName));
        account.setAccountType(parseAccountType(accountType));
        account.setSortCode(normaliseSortCode(sortCode));
        account.setAccountNumber(normaliseAccountNumber(accountNumber));
    }

    // A suggested bank typed in any case is saved as suggested, so "BARCLAYS" becomes "Barclays".
    private String normaliseBankName(String bankName) {
        if (bankName == null || bankName.isBlank()) {
            return null;
        }
        String trimmed = bankName.trim();
        return BANK_SUGGESTIONS.stream().filter(trimmed::equalsIgnoreCase).findFirst().orElse(trimmed);
    }

    private BankAccountType parseAccountType(String accountType) {
        if (accountType == null || accountType.isBlank()) {
            throw new IllegalArgumentException("Choose the type of account");
        }
        try {
            return BankAccountType.fromStored(accountType);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("'" + accountType + "' isn't a type of account");
        }
    }

    // Blank means the account isn't an ISA. "Not set" is only for accounts that were the old ISA type.
    private IsaKind parseIsaKind(String isaKind, BankAccountType type) {
        if (isaKind == null || isaKind.isBlank()) {
            return null;
        }
        IsaKind kind;
        try {
            kind = IsaKind.valueOf(isaKind.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("'" + isaKind + "' isn't a kind of ISA");
        }
        if (kind == IsaKind.NOT_SET) {
            throw new IllegalArgumentException("Choose the kind of ISA");
        }
        if (!kind.canBe(type)) {
            throw new IllegalArgumentException(cantBe(type));
        }
        return kind;
    }

    private String cantBe(BankAccountType type) {
        if (type != BankAccountType.SAVINGS && type != BankAccountType.INVESTMENTS) {
            return "Only Savings and Investments accounts can be ISAs";
        }
        return type == BankAccountType.SAVINGS
                ? "A Savings account can be a cash, Help to Buy or Lifetime ISA"
                : "An Investments account can be a stocks and shares or Lifetime ISA";
    }

    // Stored as 12-34-56. Blank (or just the dashes of an empty form) means no sort code.
    private String normaliseSortCode(String sortCode) {
        String digits = sortCode == null ? "" : sortCode.replaceAll("[\\s-]", "");
        if (digits.isEmpty()) {
            return null;
        }
        if (!digits.matches("\\d{6}")) {
            throw new IllegalArgumentException("A sort code has 6 digits");
        }
        return digits.substring(0, 2) + "-" + digits.substring(2, 4) + "-" + digits.substring(4);
    }

    private String normaliseAccountNumber(String accountNumber) {
        String digits = accountNumber == null ? "" : accountNumber.replaceAll("\\s", "");
        if (digits.isEmpty()) {
            return null;
        }
        if (!digits.matches("\\d{6,10}")) {
            throw new IllegalArgumentException("An account number has 6 to 10 digits");
        }
        return digits;
    }

    private Currency parseCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return Currency.getInstance(DEFAULT_CURRENCY);
        }
        try {
            return Currency.getInstance(currency.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("'" + currency + "' isn't a currency code");
        }
    }

    private LocalDate parseBalanceDate(String balanceDate) {
        if (balanceDate == null || balanceDate.isBlank()) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(balanceDate.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("The balance date should look like 2026-12-31");
        }
    }

    // @Transactional: transactions, file uploads, and the account itself must delete as one unit -
    // without this, each repository call commits independently, so a failure partway through
    // leaves a partial "ghost" state (e.g. transactions gone but account/uploads still present).
    @Transactional
    public void deleteAccount(int id){
        // Must stay: FileUpload -> Transaction cascade alone would miss manually-added
        // transactions (fileUpload = null, FM-23), since they aren't reachable from any
        // FileUpload's transactions list.
        transferService.beforeDeletingAccount(id);
        List<Transaction> transactions = transactionRepository.findAllByAccount_Id(id);
        for (Transaction transaction: transactions) {
            transactionRepository.deleteById(transaction.getId());
        }
        List<FileUpload> fileUploads = fileUploadRepository.findAllByBankAccount_Id(id);
        fileUploadRepository.deleteAll(fileUploads);
        columnMatchRepository.deleteAllByAccount_Id(id);
        accountBalanceRepository.deleteAllByAccount_Id(id);
        accountRepository.deleteById(id);
    }

    // FM-53: replaces the two hand-written native pagination queries from FM-52 with a single
    // Specification<Transaction>, composing account id (always required), optional inclusive date
    // range, and optional exact-match segment (AC-1/AC-8). Spring Data derives the count query
    // from the same Specification, so there's no separate countQuery string that can drift out of
    // sync with the row-fetching query.
    //
    // AC-4: today's native queries had no explicit Sort, so row order was undefined/incidental.
    // This is a deliberate behavior clarification (not implicit) - an explicit deterministic Sort
    // (date descending, then id as a tiebreaker) is added here so pagination is provably correct
    // (no duplicate/missing rows across pages) under the Specification approach.
    public Page<Transaction> getPaginatedAccountTransactions(int id, int page, int size, LocalDate startDate, LocalDate endDate, String segment) {
        validateDateRange(startDate, endDate);
        Sort sort = Sort.by(Sort.Order.desc("date"), Sort.Order.desc("id"));
        Pageable pageable = PageRequest.of(page, size, sort);

        Specification<Transaction> specification = Specification
                .where(TransactionSpecifications.hasAccountId(id))
                .and(TransactionSpecifications.dateBetween(startDate, endDate))
                .and(TransactionSpecifications.hasSegment(segment));

        return transactionRepository.findAll(specification, pageable);
    }

    // FM-52: AC-3/AC-4/AC-5. Order follows the acceptance criteria as written: reject a lone
    // param first, then an inverted range, then a future date. endDate == today is valid
    // (inclusive), matching the existing future-date check in
    // TransactionService.addManualTransaction, which rejects only isAfter(LocalDate.now()).
    private void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if ((startDate == null) != (endDate == null)) {
            throw new IllegalArgumentException("Both start date and end date are required");
        }
        if (startDate == null) {
            return;
        }
        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("Start date cannot be after end date");
        }
        if (startDate.isAfter(LocalDate.now()) || endDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Date cannot be in the future");
        }
    }
}
