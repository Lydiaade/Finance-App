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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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

    // Every balance known for the account, oldest first: the opening balance (first if it has no
    // date) and each one recorded. On the same date the recorded one comes last, so it wins, as in
    // anchorFor. Loans are negative, as in anchorFor.
    public List<BalanceAnchor> anchorsFor(BankAccount account) {
        List<BalanceAnchor> anchors = new ArrayList<>();
        anchors.add(new BalanceAnchor(
                account.getCurrentBalance() == null ? BigDecimal.ZERO : account.getCurrentBalance(),
                account.getCurrentBalanceDate()));
        List<AccountBalance> recorded = new ArrayList<>(accountBalanceRepository.findAllByAccount_IdOrderByBalanceDateDescIdDesc(account.getId()));
        Collections.reverse(recorded);
        for (AccountBalance balance : recorded) {
            anchors.add(new BalanceAnchor(balance.getBalance(), balance.getBalanceDate()));
        }
        anchors.sort(Comparator.comparing(BalanceAnchor::date, Comparator.nullsFirst(Comparator.naturalOrder())));
        if (account.getAccountType() == BankAccountType.LOAN) {
            anchors.replaceAll(anchor -> new BalanceAnchor(anchor.amount().abs().negate(), anchor.date()));
        }
        return anchors;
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
