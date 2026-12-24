package com.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// The starting groups and segments from docs/finance-rules.md, in display order. Keep the two in sync.
public final class StartingSegments {

    public static final String INCOME = "Income";
    public static final String GIVING = "Giving";
    public static final String SAVINGS = "Savings";
    public static final String SALARY = "Salary";
    public static final String REPAYMENTS_FROM_OTHERS = "Repayments from others";
    public static final String CREDIT_CARD_PAYMENT = "Credit card payment";

    public static final Map<String, List<String>> GROUPS = new LinkedHashMap<>();

    static {
        GROUPS.put(INCOME, List.of(SALARY, "Other income", "Gifts received"));
        GROUPS.put(GIVING, List.of("Tithe"));
        GROUPS.put("Bills", List.of("Phone", "TV and broadband", "Subscriptions"));
        GROUPS.put("Food", List.of("Supermarket", "Eating out"));
        GROUPS.put("Transport", List.of("Travel card", "Other transport", "Car"));
        GROUPS.put("Travel", List.of("Travel and holidays"));
        GROUPS.put("Leisure", List.of("Shopping", "Fitness", "Hobbies"));
        GROUPS.put("Personal care", List.of("Hair", "Hygiene and health", "Pampering"));
        GROUPS.put("Home and learning", List.of("Home and property", "Learning and development"));
        GROUPS.put("Other", List.of("Cultural expenses", "Cash withdrawal", REPAYMENTS_FROM_OTHERS,
                "Extra student loan payments", CREDIT_CARD_PAYMENT, "Other"));
        GROUPS.put(SAVINGS, List.of("Savings", "Investments"));
    }

    private StartingSegments() {
    }
}
