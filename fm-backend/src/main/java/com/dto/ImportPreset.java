package com.dto;

// A bank's file layout with rules of its own. Barclays puts the payee and memo in one column,
// separated by tabs, and the sort code and account number together in its Account column.
public enum ImportPreset {
    BARCLAYS
}
