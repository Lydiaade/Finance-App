package com.service;

import com.dto.AccountBalance;
import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.repository.AccountBalanceRepository;
import com.repository.AccountRepository;
import com.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Dictionary;
import java.util.Hashtable;
import java.util.List;

@Service
public class FinanceManagerService {

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountBalanceRepository accountBalanceRepository;

    // An account's balance is worked out from its latest dated balance (see anchorFor): only
    // transactions dated after that date move the calculated balance. Transfers are kept out of income and spending
    // but still count towards the balance, so the figures always add up.
    public Dictionary<String, BigDecimal> getAccountOverview() {
        BigDecimal startingBalance = BigDecimal.ZERO;
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalSpending = BigDecimal.ZERO;
        BigDecimal netTransfers = BigDecimal.ZERO;

        for (BankAccount account : accountRepository.findAll()) {
            BalanceAnchor anchor = anchorFor(account);
            startingBalance = startingBalance.add(anchor.amount());
            for (Transaction transaction : transactionsSince(account, anchor)) {
                switch (transaction.getType()) {
                    case INCOME -> totalIncome = totalIncome.add(transaction.getAmount());
                    case SPENDING -> totalSpending = totalSpending.subtract(transaction.getAmount());
                    case TRANSFER -> netTransfers = netTransfers.add(transaction.getAmount());
                }
            }
        }

        Dictionary<String, BigDecimal> accountOverview = new Hashtable<>();
        accountOverview.put("startingBalance", startingBalance);
        accountOverview.put("totalIncome", totalIncome);
        accountOverview.put("totalSpending", totalSpending);
        accountOverview.put("netTransfers", netTransfers);
        accountOverview.put("currentBalance", startingBalance.add(totalIncome).subtract(totalSpending).add(netTransfers));
        return accountOverview;
    }

    public BigDecimal calculateAccountBalance(BankAccount account) {
        return calculateAccountBalance(account, anchorFor(account));
    }

    public BigDecimal calculateAccountBalance(BankAccount account, BalanceAnchor anchor) {
        return anchor.amount().add(getTotalAmount(transactionsSince(account, anchor)));
    }

    // The latest of the opening balance (entered with the account) and any balance recorded since.
    // On the same date, a recorded balance wins over the opening one. A balance on a date is the
    // balance at the end of that day. A loan's balance is always owed, so it counts as negative
    // even if entered without the minus; repayments after it then reduce what's owed.
    public BalanceAnchor anchorFor(BankAccount account) {
        BalanceAnchor anchor = latestAnchor(account);
        if (account.getAccountType() == BankAccountType.LOAN) {
            return new BalanceAnchor(anchor.amount().abs().negate(), anchor.date());
        }
        return anchor;
    }

    private BalanceAnchor latestAnchor(BankAccount account) {
        BalanceAnchor opening = new BalanceAnchor(
                account.getCurrentBalance() == null ? BigDecimal.ZERO : account.getCurrentBalance(),
                account.getCurrentBalanceDate());
        List<AccountBalance> recorded = accountBalanceRepository.findAllByAccount_IdOrderByBalanceDateDescIdDesc(account.getId());
        if (recorded.isEmpty()) {
            return opening;
        }
        AccountBalance latest = recorded.get(0);
        if (opening.date() != null && opening.date().isAfter(latest.getBalanceDate())) {
            return opening;
        }
        return new BalanceAnchor(latest.getBalance(), latest.getBalanceDate());
    }

    public BigDecimal getTotalAmount(List<Transaction> transactions) {
        BigDecimal inflow = new BigDecimal(0);
        for (Transaction transaction : transactions) {
            inflow = inflow.add(transaction.getAmount());
        }
        return inflow;
    }

    public BigDecimal getIncomeMinusSpending(List<Transaction> transactions) {
        BigDecimal total = BigDecimal.ZERO;
        for (Transaction transaction : transactions) {
            if (transaction.getType() != TransactionType.TRANSFER) {
                total = total.add(transaction.getAmount());
            }
        }
        return total;
    }

    private List<Transaction> transactionsSince(BankAccount account, BalanceAnchor anchor) {
        if (anchor.date() == null) {
            return transactionRepository.findAllByAccount_Id(account.getId());
        }
        return transactionRepository.findAllByAccount_IdAndDateAfter(account.getId(), anchor.date());
    }
}
