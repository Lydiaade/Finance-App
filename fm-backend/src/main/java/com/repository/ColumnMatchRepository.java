package com.repository;

import com.dto.ColumnMatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ColumnMatchRepository extends JpaRepository<ColumnMatch, Integer> {

    Optional<ColumnMatch> findByAccount_Id(int accountId);

    void deleteAllByAccount_Id(int accountId);
}
