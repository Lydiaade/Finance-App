package com.repository;

import com.dto.AccountBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AccountBalanceRepository extends JpaRepository<AccountBalance, Integer> {

    // Newest first: by balance date, then the one entered last.
    List<AccountBalance> findAllByAccount_IdOrderByBalanceDateDescIdDesc(int accountId);

    void deleteAllByAccount_Id(int accountId);
}
