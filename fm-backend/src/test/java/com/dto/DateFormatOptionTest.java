package com.dto;

import org.junit.jupiter.api.Test;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;

import static com.dto.DateFormatOption.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DateFormatOptionTest {

    private static final LocalDate FEB_27 = LocalDate.of(2026, 2, 27);
    private static final LocalDate JULY_28 = LocalDate.of(2026, 7, 28);

    @Test
    void monthNamesCanBeFullOrShort() {
        for (String text : new String[]{"27 February 2026", "27 Feb 2026", "27 FEBRUARY 2026", "27-Feb-2026", "27 February 2026 14:05"}) {
            assertEquals(FEB_27, DAY_MONTH_NAME_YEAR.read(text), text);
        }
        assertEquals(LocalDate.of(2026, 5, 1), DAY_MONTH_NAME_YEAR.read("1 May 2026"));
        assertEquals(LocalDate.of(2026, 9, 5), DAY_MONTH_NAME_YEAR.read("05 Sept 2026"));
        assertEquals(LocalDate.of(2026, 9, 5), DAY_MONTH_NAME_YEAR.read("5 September 2026"));
    }

    @Test
    void timesAreIgnored() {
        for (String text : new String[]{"2026-07-28", "2026-07-28 20:39:32", "2026-07-28T20:39:32", "2026-07-28 20:39:32+00:00",
                "2026-07-28T20:39:32Z", "2026-07-28T20:39:32.123456Z", "2026-07-28 20:39:32 UTC", "2026-07-28 20:39+0000", "2026-07-28 20:39:32+00"}) {
            assertEquals(JULY_28, YEAR_MONTH_DAY.read(text), text);
        }
    }

    @Test
    void aTimeWithAZoneGivesTheDateInTheUk() {
        assertEquals(LocalDate.of(2026, 8, 1), YEAR_MONTH_DAY.read("2026-07-31 23:30:00+00:00"));
        assertEquals(LocalDate.of(2026, 7, 31), YEAR_MONTH_DAY.read("2026-07-31 23:30:00+01:00"));
        assertEquals(LocalDate.of(2026, 1, 31), YEAR_MONTH_DAY.read("2026-01-31 23:30:00+00:00"));
        assertEquals(LocalDate.of(2026, 7, 31), YEAR_MONTH_DAY.read("2026-07-31 23:30:00"));
    }

    @Test
    void datesWithOneMeaningAreReadWhateverIsChosen() {
        assertEquals(FEB_27, DAY_MONTH_YEAR.read("27 February 2026"));
        assertEquals(JULY_28, MONTH_DAY_YEAR.read("2026-07-28 20:39:32+00:00"));
    }

    @Test
    void theChoiceDecidesWhichPartIsTheDay() {
        assertEquals(LocalDate.of(2026, 6, 5), DAY_MONTH_YEAR.read("05/06/2026"));
        assertEquals(LocalDate.of(2026, 5, 6), MONTH_DAY_YEAR.read("05/06/2026"));
        assertEquals(Optional.empty(), recognise("05/06/2026"));
    }

    @Test
    void datesThatCannotExistAreRefused() {
        for (String text : new String[]{"30 February 2026", "27 Febtober 2026", "2026-02-30", "2026-07-28 25:00:00+00:00", "31/31/2026", "soon"}) {
            assertThrows(DateTimeException.class, () -> DAY_MONTH_YEAR.read(text), text);
        }
    }
}
