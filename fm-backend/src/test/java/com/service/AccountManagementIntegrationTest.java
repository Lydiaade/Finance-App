package com.service;

import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.IsaKind;
import com.dto.request.NewBankAccountRequest;
import com.dto.request.UpdateAccountRequest;
import com.repository.AccountRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.io.FileNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@Import({AccountService.class, FinanceManagerService.class, TransferService.class})
class AccountManagementIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private EntityManager entityManager;

    private NewBankAccountRequest request(String name, String type, String sortCode, String accountNumber, Boolean main) {
        return new NewBankAccountRequest(name, sortCode, accountNumber, new BigDecimal("10.00"), type, "Monzo", "GBP", "2026-12-01", main);
    }

    private BankAccount reload(BankAccount account) {
        entityManager.flush();
        entityManager.clear();
        return accountRepository.findById(account.getId()).orElseThrow();
    }

    private NewBankAccountRequest isaRequest(String type, String isaKind) {
        return new NewBankAccountRequest("ISA", null, null, BigDecimal.ZERO, type, "Vanguard", "GBP", "2026-12-01", false, isaKind);
    }

    @Test
    void savingsCanBeACashHelpToBuyOrLifetimeIsaAndInvestmentsAStocksAndSharesOrLifetimeIsa() {
        for (String kind : new String[]{"CASH", "HELP_TO_BUY", "LIFETIME"}) {
            assertEquals(IsaKind.valueOf(kind), reload(accountService.createAccount(isaRequest("SAVINGS", kind))).getIsaKind());
        }
        for (String kind : new String[]{"STOCKS_AND_SHARES", "LIFETIME"}) {
            assertEquals(IsaKind.valueOf(kind), reload(accountService.createAccount(isaRequest("INVESTMENTS", kind))).getIsaKind());
        }
        assertNull(reload(accountService.createAccount(isaRequest("SAVINGS", ""))).getIsaKind());
    }

    @Test
    void anyOtherPairingIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> accountService.createAccount(isaRequest("INVESTMENTS", "CASH")));
        assertThrows(IllegalArgumentException.class, () -> accountService.createAccount(isaRequest("SAVINGS", "STOCKS_AND_SHARES")));
        assertThrows(IllegalArgumentException.class, () -> accountService.createAccount(isaRequest("CURRENT", "CASH")));
        assertThrows(IllegalArgumentException.class, () -> accountService.createAccount(isaRequest("PENSION", "LIFETIME")));
        assertThrows(IllegalArgumentException.class, () -> accountService.createAccount(isaRequest("SAVINGS", "NOT_SET")));
        assertThrows(IllegalArgumentException.class, () -> accountService.createAccount(isaRequest("SAVINGS", "PREMIUM_BONDS")));
        assertThrows(IllegalArgumentException.class, () -> accountService.createAccount(isaRequest("ISA", null)));
    }

    @Test
    void anAccountCanBeChangedToOrFromAnIsa() throws FileNotFoundException {
        BankAccount savings = accountService.createAccount(isaRequest("SAVINGS", null));

        accountService.updateAccount(savings.getId(), new UpdateAccountRequest(null, null, null, null, null, null, "CASH"));
        assertEquals(IsaKind.CASH, reload(savings).getIsaKind());

        accountService.updateAccount(savings.getId(), new UpdateAccountRequest(null, null, "INVESTMENTS", null, null, null, "STOCKS_AND_SHARES"));
        assertEquals(BankAccountType.INVESTMENTS, reload(savings).getAccountType());
        assertEquals(IsaKind.STOCKS_AND_SHARES, reload(savings).getIsaKind());

        accountService.updateAccount(savings.getId(), new UpdateAccountRequest(null, null, null, null, null, null, ""));
        assertNull(reload(savings).getIsaKind());
    }

    @Test
    void changingTheTypeToOneTheIsaCantBeIsRefused() {
        BankAccount isa = accountService.createAccount(isaRequest("SAVINGS", "CASH"));

        assertThrows(IllegalArgumentException.class,
                () -> accountService.updateAccount(isa.getId(), new UpdateAccountRequest(null, null, "CURRENT", null, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> accountService.updateAccount(isa.getId(), new UpdateAccountRequest(null, null, "INVESTMENTS", null, null, null)));
    }

    @Test
    void anIsaWhoseKindIsNotSetKeepsItUntilOneIsChosen() throws FileNotFoundException {
        BankAccount old = accountService.createAccount(isaRequest("SAVINGS", null));
        old.setIsaKind(IsaKind.NOT_SET);
        accountRepository.save(old);

        accountService.updateAccount(old.getId(), new UpdateAccountRequest("Renamed", null, null, null, null, null));
        assertEquals(IsaKind.NOT_SET, reload(old).getIsaKind());

        accountService.updateAccount(old.getId(), new UpdateAccountRequest(null, null, "INVESTMENTS", null, null, null, "STOCKS_AND_SHARES"));
        assertEquals(IsaKind.STOCKS_AND_SHARES, reload(old).getIsaKind());
    }

    @Test
    void anAccountSavedBeforeTheNewTypesStillLoads() {
        entityManager.createNativeQuery("INSERT INTO bank_account (id, name, account_type, bank_name, currency, "
                + "current_balance, current_balance_date, is_main_bank_account, sort_code, account_number) "
                + "VALUES (900, 'Old current', 'DEBIT', 'BARCLAYS', 'GBP', 0, DATE '2025-01-01', false, '11-22-33', '12345678')")
                .executeUpdate();
        entityManager.clear();

        BankAccount old = accountRepository.findById(900).orElseThrow();

        assertEquals(BankAccountType.CURRENT, old.getAccountType());
        assertEquals("BARCLAYS", old.getBankName());
        assertEquals("11-22-33", old.getSortCode());
    }

    @Test
    void aCreditCardCanBeSavedWithNoSortCodeOrAccountNumber() {
        BankAccount card = accountService.createAccount(request(" Amex ", "CREDIT_CARD", "--", "", false));

        BankAccount saved = reload(card);
        assertEquals("Amex", saved.getName());
        assertEquals(BankAccountType.CREDIT_CARD, saved.getAccountType());
        assertNull(saved.getSortCode());
        assertNull(saved.getAccountNumber());
        assertEquals("Monzo", saved.getBankName());
        assertEquals(Currency.getInstance("GBP"), saved.getCurrency());
    }

    @Test
    void aSortCodeIsSavedWithDashesAndBothAreChecked() {
        BankAccount current = accountService.createAccount(request("Current", "CURRENT", "11 22 33", "1234 5678", false));

        assertEquals("11-22-33", current.getSortCode());
        assertEquals("12345678", current.getAccountNumber());
        assertEquals("A sort code has 6 digits", assertThrows(IllegalArgumentException.class,
                () -> accountService.createAccount(request("Current", "CURRENT", "11-22", "", false))).getMessage());
        assertEquals("An account number has 6 to 10 digits", assertThrows(IllegalArgumentException.class,
                () -> accountService.createAccount(request("Current", "CURRENT", "", "12AB", false))).getMessage());
    }

    @Test
    void aNameAndAKnownTypeAreNeeded() {
        assertEquals("Give the account a name", assertThrows(IllegalArgumentException.class,
                () -> accountService.createAccount(request(" ", "CURRENT", "", "", false))).getMessage());
        assertEquals("Choose the type of account", assertThrows(IllegalArgumentException.class,
                () -> accountService.createAccount(request("Account", null, "", "", false))).getMessage());
        assertEquals("'MORTGAGE' isn't a type of account", assertThrows(IllegalArgumentException.class,
                () -> accountService.createAccount(request("Account", "MORTGAGE", "", "", false))).getMessage());
        assertEquals("Names can be up to 100 characters", assertThrows(IllegalArgumentException.class,
                () -> accountService.createAccount(request("A".repeat(101), "CURRENT", "", "", false))).getMessage());
    }

    @Test
    void currencyAndBalanceHaveSensibleDefaults() {
        BankAccount account = accountService.createAccount(
                new NewBankAccountRequest("Pot", null, null, null, "SAVINGS", null, null, null, null));

        assertEquals(Currency.getInstance("GBP"), account.getCurrency());
        assertEquals(0, account.getCurrentBalance().signum());
        assertEquals(LocalDate.now(), account.getCurrentBalanceDate());
        assertNull(account.getBankName());
        assertThrows(IllegalArgumentException.class, () -> accountService.createAccount(
                new NewBankAccountRequest("Pot", null, null, null, "SAVINGS", null, "POUNDS", null, null)));
    }

    @Test
    void onlyOneAccountIsTheMainOne() {
        BankAccount first = accountService.createAccount(request("First", "CURRENT", "", "", true));
        BankAccount second = accountService.createAccount(request("Second", "CURRENT", "", "", true));

        assertFalse(reload(first).isMainBankAccount());
        assertTrue(reload(second).isMainBankAccount());
    }

    @Test
    void editingChangesTheDetailsAndCanClearOptionalOnes() throws FileNotFoundException {
        BankAccount account = accountService.createAccount(request("Current", "CURRENT", "112233", "12345678", false));

        accountService.updateAccount(account.getId(),
                new UpdateAccountRequest("Joint card", "Barclaycard", "CREDIT_CARD", "", " ", null));

        BankAccount edited = reload(account);
        assertEquals("Joint card", edited.getName());
        assertEquals("Barclaycard", edited.getBankName());
        assertEquals(BankAccountType.CREDIT_CARD, edited.getAccountType());
        assertNull(edited.getSortCode());
        assertNull(edited.getAccountNumber());
    }

    @Test
    void anEditThatLeavesFieldsOutKeepsThemSoAnOldAccountKeepsItsDetails() throws FileNotFoundException {
        entityManager.createNativeQuery("INSERT INTO bank_account (id, name, account_type, bank_name, currency, "
                + "current_balance, current_balance_date, is_main_bank_account, sort_code, account_number) "
                + "VALUES (901, 'Old current', 'DEBIT', 'BARCLAYS', 'GBP', 0, DATE '2025-01-01', true, '11-22-33', '12345678')")
                .executeUpdate();
        entityManager.clear();

        accountService.updateAccount(901, new UpdateAccountRequest("Everyday", null, null, null, null, null));

        BankAccount edited = accountRepository.findById(901).orElseThrow();
        assertEquals("Everyday", edited.getName());
        assertEquals(BankAccountType.CURRENT, edited.getAccountType());
        assertEquals("Barclays", edited.getBankName());
        assertEquals("11-22-33", edited.getSortCode());
        assertEquals("12345678", edited.getAccountNumber());
        assertTrue(edited.isMainBankAccount());
    }

    @Test
    void aSuggestedBankTypedInAnyCaseIsSavedAsSuggested() {
        assertEquals("NatWest", accountService.createAccount(
                new NewBankAccountRequest("A", null, null, null, "CURRENT", " natwest ", null, null, null)).getBankName());
        assertEquals("My Credit Union", accountService.createAccount(
                new NewBankAccountRequest("B", null, null, null, "CURRENT", "My Credit Union", null, null, null)).getBankName());
    }

    @Test
    void aNewAccountIsOnlyMainWhenAskedFor() {
        BankAccount main = accountService.createAccount(request("Main", "CURRENT", "", "", true));
        accountService.createAccount(request("Card", "CREDIT_CARD", "", "", false));
        accountService.createAccount(request("Pot", "SAVINGS", "", "", null));

        assertTrue(reload(main).isMainBankAccount());
    }

    @Test
    void editingCanMoveOrClearTheMainAccountAndLeavesItWhenNotSent() throws FileNotFoundException {
        BankAccount first = accountService.createAccount(request("First", "CURRENT", "", "", true));
        BankAccount second = accountService.createAccount(request("Second", "CURRENT", "", "", false));

        accountService.updateAccount(second.getId(), new UpdateAccountRequest("Second", null, "CURRENT", null, null, true));
        assertFalse(reload(first).isMainBankAccount());
        assertTrue(reload(second).isMainBankAccount());

        accountService.updateAccount(second.getId(), new UpdateAccountRequest("Second again", null, "CURRENT", null, null, null));
        assertTrue(reload(second).isMainBankAccount());

        accountService.updateAccount(second.getId(), new UpdateAccountRequest("Second", null, "CURRENT", null, null, false));
        assertFalse(reload(second).isMainBankAccount());
    }

    @Test
    void editingAMissingAccountOrWithBadDetailsFails() {
        assertThrows(FileNotFoundException.class, () -> accountService.updateAccount(9999,
                new UpdateAccountRequest("Name", null, "CURRENT", null, null, null)));
        BankAccount account = accountService.createAccount(request("Current", "CURRENT", "", "", false));
        assertThrows(IllegalArgumentException.class, () -> accountService.updateAccount(account.getId(),
                new UpdateAccountRequest("Name", null, "CURRENT", "123", null, null)));
    }
}
