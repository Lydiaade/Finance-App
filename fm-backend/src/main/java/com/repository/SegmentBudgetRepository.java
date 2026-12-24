package com.repository;

import com.dto.SegmentBudget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface SegmentBudgetRepository extends JpaRepository<SegmentBudget, Integer> {

    List<SegmentBudget> findAllByOrderBySegment_IdAscStartMonthAsc();

    Optional<SegmentBudget> findBySegment_IdAndStartMonth(int segmentId, LocalDate startMonth);

    long deleteAllBySegment_Id(int segmentId);

    List<SegmentBudget> findAllBySegment_IdOrderByStartMonthAsc(int segmentId);
}
