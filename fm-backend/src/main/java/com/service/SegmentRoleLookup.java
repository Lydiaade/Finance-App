package com.service;

import com.dto.Segment;
import com.dto.SegmentRole;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Finds how a transaction's segment counts, the same way the monthly review does: names match
// ignoring case, the oldest segment wins a duplicate name, and an unknown name has no role.
public class SegmentRoleLookup {

    private final Map<String, Segment> segmentsByName = new HashMap<>();

    public SegmentRoleLookup(List<Segment> segments) {
        segments.stream()
                .sorted(Comparator.comparingInt(Segment::getId))
                .forEach(segment -> segmentsByName.putIfAbsent(key(segment.getName()), segment));
    }

    public SegmentRole roleOf(String segmentName) {
        Segment segment = segmentsByName.get(key(segmentName));
        return segment == null ? null : StartingSegments.effectiveRole(segment);
    }

    private static String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }
}
