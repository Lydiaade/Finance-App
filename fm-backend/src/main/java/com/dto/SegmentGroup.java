package com.dto;

import jakarta.persistence.*;

@Entity
@Table(name = "segment_group")
public class SegmentGroup {

    @Id
    @SequenceGenerator(
            name = "segment_group_id_sequence",
            sequenceName = "segment_group_id_sequence",
            allocationSize = 1
    )
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "segment_group_id_sequence"
    )
    private int id;

    private String name;

    private int position;

    public SegmentGroup() {
    }

    public SegmentGroup(String name, int position) {
        this.name = name;
        this.position = position;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getPosition() {
        return position;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}
