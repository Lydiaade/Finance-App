package com.repository;

import com.dto.IsaAllowance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IsaAllowanceRepository extends JpaRepository<IsaAllowance, Integer> {

    Optional<IsaAllowance> findByStartYear(int startYear);

    // The latest year before this one that has an allowance, to suggest for a new tax year.
    Optional<IsaAllowance> findFirstByStartYearLessThanOrderByStartYearDesc(int startYear);
}
