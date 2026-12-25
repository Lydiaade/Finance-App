package com.service;

import com.dto.AccountBalance;
import com.dto.BankAccount;
import com.dto.BankAccountType;
import com.dto.Transaction;
import com.dto.TransactionType;
import com.repository.AccountBalanceRepository;
import com.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class FinanceManagerService {

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AccountBalanceRepository accountBalanceRepository;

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
