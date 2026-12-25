package com.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.util.Objects;

@Entity
public class Segment {

    @Id
    @SequenceGenerator(
            name = "segment_id_sequence",
            sequenceName = "segment_id_sequence",
            allocationSize = 1
    )
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "segment_id_sequence"
    )
    private int id;

    private String name;

    @ManyToOne
    @JoinColumn(name = "group_id")
    private SegmentGroup group;

    // Archived segments leave the pickers and lists but keep their history. Null means not archived.
    private Boolean archived;

    // Money moved out in this segment counts towards the ISA allowance. Null means it doesn't.
    private Boolean countsTowardsIsa;

    // A budget set aside for a few payments (bills, holidays) rather than spread through the month
    // (food). Null means spread.
    private Boolean setAside;

    // Null only for segments saved before roles existed, until SegmentService.assignMissingRoles runs.
    @Enumerated(EnumType.STRING)
    private SegmentRole role;

    public Segment(String name) {
        this.name = name;
        this.role = SegmentRole.SPENDING;
    }

    public Segment(String name, SegmentRole role) {
        this.name = name;
        this.role = role;
    }

    public Segment() {

    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public SegmentRole getRole() {
        return role == null ? SegmentRole.SPENDING : role;
    }

    // The stored role, which is null until a segment saved before roles existed is given one.
    @JsonIgnore
    public SegmentRole getStoredRole() {
        return role;
    }

    public void setRole(SegmentRole role) {
        this.role = role;
    }

    public boolean isArchived() {
        return Boolean.TRUE.equals(archived);
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public boolean isSetAside() {
        return Boolean.TRUE.equals(setAside);
    }

    public void setSetAside(boolean setAside) {
        this.setAside = setAside;
    }

    public boolean isCountsTowardsIsa() {
        return Boolean.TRUE.equals(countsTowardsIsa);
    }

    public void setCountsTowardsIsa(boolean countsTowardsIsa) {
        this.countsTowardsIsa = countsTowardsIsa;
    }

    public SegmentGroup getGroup() {
        return group;
    }

    public void setGroup(SegmentGroup group) {
        this.group = group;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Segment segment = (Segment) o;
        return Objects.equals(id, segment.id) && Objects.equals(name, segment.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name);
    }

    @Override
    public String toString() {
        return "Segment{" +
                "id=" + id +
                ", name='" + name + '\'' +
                '}';
    }
}


