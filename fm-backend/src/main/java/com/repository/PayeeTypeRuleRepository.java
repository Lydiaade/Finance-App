package com.repository;

import com.dto.PayeeTypeRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PayeeTypeRuleRepository extends JpaRepository<PayeeTypeRule, Integer> {

    // JPQL for the same reason as PayeeSegmentRuleRepository.findByPaidTo: the attribute is "paid_to".
    @Query("SELECT r FROM PayeeTypeRule r WHERE r.paid_to = :paidTo")
    Optional<PayeeTypeRule> findByPaidTo(@Param("paidTo") String paidTo);
}
