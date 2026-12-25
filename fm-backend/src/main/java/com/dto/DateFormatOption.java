package com.dto;

import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.Locale;

// How dates are written in a bank file. Numeric dates may use /, - or . between the parts.
public enum DateFormatOption {
    DAY_MONTH_YEAR("d/M/uuuu", "dd/mm/yyyy"),
    MONTH_DAY_YEAR("M/d/uuuu", "mm/dd/yyyy"),
    YEAR_MONTH_DAY("uuuu/M/d", "yyyy-mm-dd"),
    DAY_MONTH_NAME_YEAR("d MMM uuuu", "dd Mon yyyy");

    private final DateTimeFormatter formatter;
    private final String example;

    DateFormatOption(String pattern, String example) {
        // English month names in any case ("Sep", "SEP"), whatever the server's language.
        this.formatter = new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern)
                .toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
        this.example = example;
    }

    public DateTimeFormatter formatter() {
        return formatter;
    }

    public String example() {
        return example;
    }

    public boolean isNumeric() {
        return this != DAY_MONTH_NAME_YEAR;
    }
}
