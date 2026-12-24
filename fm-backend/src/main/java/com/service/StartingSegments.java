package com.service;

import com.dto.SegmentRole;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// The starting groups and segments from docs/finance-rules.md, in display order. Keep the two in sync.
public final class StartingSegments {

    public record StartingSegment(String name, SegmentRole role) {
    }

    public static final String INCOME = "Income";
    public static final String GIVING = "Giving";
    public static final String SAVINGS = "Savings";
    public static final String SALARY = "Salary";
    public static final String REPAYMENTS_FROM_OTHERS = "Repayments from others";
    public static final String CREDIT_CARD_PAYMENT = "Credit card payment";

    public static final Map<String, List<StartingSegment>> GROUPS = new LinkedHashMap<>();

    static {
        GROUPS.put(INCOME, List.of(
                new StartingSegment(SALARY, SegmentRole.TAKE_HOME_PAY),
                new StartingSegment("Other income", SegmentRole.OTHER_INCOME),
                new StartingSegment("Gifts received", SegmentRole.OTHER_INCOME)));
        GROUPS.put(GIVING, List.of(new StartingSegment("Tithe", SegmentRole.GIVING)));
        GROUPS.put("Bills", spending("Phone", "TV and broadband", "Subscriptions"));
        GROUPS.put("Food", spending("Supermarket", "Eating out"));
        GROUPS.put("Transport", spending("Travel card", "Other transport", "Car"));
        GROUPS.put("Travel", spending("Travel and holidays"));
        GROUPS.put("Leisure", spending("Shopping", "Fitness", "Hobbies"));
        GROUPS.put("Personal care", spending("Hair", "Hygiene and health", "Pampering"));
        GROUPS.put("Home and learning", spending("Home and property", "Learning and development"));
        GROUPS.put("Other", List.of(
                new StartingSegment("Cultural expenses", SegmentRole.SPENDING),
                new StartingSegment("Cash withdrawal", SegmentRole.SPENDING),
                new StartingSegment(REPAYMENTS_FROM_OTHERS, SegmentRole.REPAYMENT),
                new StartingSegment("Extra student loan payments", SegmentRole.SPENDING),
                new StartingSegment(CREDIT_CARD_PAYMENT, SegmentRole.TRANSFER_ONLY),
                new StartingSegment("Other", SegmentRole.SPENDING)));
        GROUPS.put(SAVINGS, List.of(
                new StartingSegment("Savings", SegmentRole.SAVINGS),
                new StartingSegment("Investments", SegmentRole.SAVINGS)));
    }

    private static List<StartingSegment> spending(String... names) {
        return java.util.Arrays.stream(names).map(name -> new StartingSegment(name, SegmentRole.SPENDING)).toList();
    }

    // The role a segment saved before roles existed most likely has, from its name or group.
    public static SegmentRole inferRole(String name, String groupName) {
        if (SALARY.equalsIgnoreCase(name)) return SegmentRole.TAKE_HOME_PAY;
        if (REPAYMENTS_FROM_OTHERS.equalsIgnoreCase(name)) return SegmentRole.REPAYMENT;
        if (CREDIT_CARD_PAYMENT.equalsIgnoreCase(name)) return SegmentRole.TRANSFER_ONLY;
        if (INCOME.equalsIgnoreCase(groupName)) return SegmentRole.OTHER_INCOME;
        if (GIVING.equalsIgnoreCase(groupName)) return SegmentRole.GIVING;
        if (SAVINGS.equalsIgnoreCase(groupName)) return SegmentRole.SAVINGS;
        return SegmentRole.SPENDING;
    }

    private StartingSegments() {
    }
}
