package com.service;

import com.dto.BankAccount;
import com.dto.Transaction;
import com.dto.TransactionType;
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

    // An account's stored balance and date are its opening balance: only transactions dated
    // after that date move the calculated balance. Transfers are kept out of income and spending
    // but still count towards the balance, so the figures always add up.
    public Dictionary<String, BigDecimal> getAccountOverview() {
        BigDecimal startingBalance = BigDecimal.ZERO;
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalSpending = BigDecimal.ZERO;
        BigDecimal netTransfers = BigDecimal.ZERO;

        for (BankAccount account : accountRepository.findAll()) {
            startingBalance = startingBalance.add(getOpeningBalance(account));
            for (Transaction transaction : getTransactionsSinceOpeningBalance(account)) {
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
        return getOpeningBalance(account).add(getTotalAmount(getTransactionsSinceOpeningBalance(account)));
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

    private BigDecimal getOpeningBalance(BankAccount account) {
        return account.getCurrentBalance() == null ? BigDecimal.ZERO : account.getCurrentBalance();
    }

    private List<Transaction> getTransactionsSinceOpeningBalance(BankAccount account) {
        if (account.getCurrentBalanceDate() == null) {
            return transactionRepository.findAllByAccount_Id(account.getId());
        }
        return transactionRepository.findAllByAccount_IdAndDateAfter(account.getId(), account.getCurrentBalanceDate());
    }
}
