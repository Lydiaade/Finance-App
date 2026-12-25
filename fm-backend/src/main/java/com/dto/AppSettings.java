package com.dto;

import jakarta.persistence.*;

// App-wide settings, kept on the server so every screen and device agree. There is one row.
@Entity
@Table(name = "app_settings")
public class AppSettings {

    public static final int ID = 1;

    @Id
    private int id = ID;

    // Null means not set yet, which is the default: carry over.
    private Boolean carryOverBudgets;

    public int getId() {
        return id;
    }

    public boolean isCarryOverBudgets() {
        return carryOverBudgets == null || carryOverBudgets;
    }

    public void setCarryOverBudgets(boolean carryOverBudgets) {
        this.carryOverBudgets = carryOverBudgets;
    }
}
