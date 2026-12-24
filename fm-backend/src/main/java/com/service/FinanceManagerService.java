package com.service;

import com.dto.BankAccount;
import com.dto.Transaction;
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
    // after that date move the calculated balance.
    public Dictionary<String, BigDecimal> getAccountOverview() {
        BigDecimal startingBalance = BigDecimal.ZERO;
        BigDecimal totalInflow = BigDecimal.ZERO;
        BigDecimal totalOutflow = BigDecimal.ZERO;

        for (BankAccount account : accountRepository.findAll()) {
            startingBalance = startingBalance.add(getOpeningBalance(account));
            for (Transaction transaction : getTransactionsSinceOpeningBalance(account)) {
                if (transaction.getAmount().signum() > 0) {
                    totalInflow = totalInflow.add(transaction.getAmount());
                } else {
                    totalOutflow = totalOutflow.add(transaction.getAmount().negate());
                }
            }
        }

        Dictionary<String, BigDecimal> accountOverview = new Hashtable<>();
        accountOverview.put("startingBalance", startingBalance);
        accountOverview.put("totalInflow", totalInflow);
        accountOverview.put("totalOutflow", totalOutflow);
        accountOverview.put("currentBalance", startingBalance.add(totalInflow).subtract(totalOutflow));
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
