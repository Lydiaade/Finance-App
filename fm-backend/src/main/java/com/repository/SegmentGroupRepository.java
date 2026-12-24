package com.repository;

import com.dto.SegmentGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SegmentGroupRepository extends JpaRepository<SegmentGroup, Integer> {

    Optional<SegmentGroup> findByNameIgnoreCase(String name);

    Optional<SegmentGroup> findByNameIgnoreCaseAndIdNot(String name, int id);

    List<SegmentGroup> findAllByOrderByPositionAsc();
}
