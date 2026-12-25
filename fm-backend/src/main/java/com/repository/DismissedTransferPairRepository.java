package com.repository;

import com.dto.DismissedTransferPair;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DismissedTransferPairRepository extends JpaRepository<DismissedTransferPair, Integer> {

    boolean existsByOutTransactionIdAndInTransactionId(int outTransactionId, int inTransactionId);
}
