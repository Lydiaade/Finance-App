package com.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// How dates are written in a bank file. Numeric dates may use /, - or . between the parts.
public enum DateFormatOption {
    DAY_MONTH_YEAR("d/M/uuuu", "dd/mm/yyyy"),
    MONTH_DAY_YEAR("M/d/uuuu", "mm/dd/yyyy"),
    YEAR_MONTH_DAY("uuuu/M/d", "yyyy-mm-dd"),
    // The full name or the first three letters: "27 February 2026" or "27 Feb 2026".
    DAY_MONTH_NAME_YEAR("d [MMMM][MMM] uuuu", "dd Month yyyy");

    private static final ZoneId UK = ZoneId.of("Europe/London");

    // "2026-07-28 20:39:32+00:00", "2026-07-28T20:39:32Z": a date and time that says its time zone.
    private static final Pattern TIME_WITH_ZONE = Pattern.compile(
            "(\\d{4}-\\d{2}-\\d{2})[\\sT]+(\\d{2}:\\d{2}(?::\\d{2}(?:\\.\\d{1,9})?)?)\\s*(?:(Z|UTC)|([+-]\\d{2}):?(\\d{2})?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern YEAR_FIRST = Pattern.compile("\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}(?!\\d).*");
    private static final Pattern MONTH_NAME = Pattern.compile("(\\d{1,2})[\\s-]+([A-Za-z]{3,9})[\\s-]+(\\d{4})(?!\\d).*");

    private final DateTimeFormatter formatter;
    private final String example;

    DateFormatOption(String pattern, String example) {
        // English month names in any case ("Sep", "SEP"), whatever the server's language.
        this.formatter = new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern)
                .toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
        this.example = example;
    }

    public String example() {
        return example;
    }

    // The way a date is written when it can only be read one way: the year first, or the month as
    // a name. Empty for dates like 05/06/2026, where the day and month can't be told apart.
    public static Optional<DateFormatOption> recognise(String text) {
        String date = text.trim();
        if (YEAR_FIRST.matcher(date).matches()) {
            return Optional.of(YEAR_MONTH_DAY);
        }
        if (MONTH_NAME.matcher(date).matches()) {
            return Optional.of(DAY_MONTH_NAME_YEAR);
        }
        return Optional.empty();
    }

    // Reads a date from a bank file, throwing DateTimeException if it can't. A date that can only be
    // read one way is read that way, so a wrong choice of format only matters for dates like 05/06/2026.
    public LocalDate read(String text) {
        String date = text.trim();
        return recognise(date).orElse(this).parse(date);
    }

    // A time after the date is ignored, unless it says its time zone: then the date is the one it was
    // in the UK, so 23:30 UTC on 31 July, which is 00:30 on 1 August here, counts in August.
    private LocalDate parse(String date) {
        if (this == DAY_MONTH_NAME_YEAR) {
            Matcher parts = MONTH_NAME.matcher(date);
            if (parts.matches()) {
                String month = parts.group(2).equalsIgnoreCase("Sept") ? "Sep" : parts.group(2);
                return LocalDate.parse(parts.group(1) + " " + month + " " + parts.group(3), formatter);
            }
            return LocalDate.parse(date, formatter);
        }
        Matcher zoned = TIME_WITH_ZONE.matcher(date);
        if (zoned.matches()) {
            String minutes = zoned.group(5) == null ? "00" : zoned.group(5);
            String offset = zoned.group(3) != null ? "Z" : zoned.group(4) + ":" + minutes;
            return OffsetDateTime.parse(zoned.group(1) + "T" + zoned.group(2) + offset)
                    .atZoneSameInstant(UK).toLocalDate();
        }
        return LocalDate.parse(date.split("[\\sT]")[0].replaceAll("[-.]", "/"), formatter);
    }
}
